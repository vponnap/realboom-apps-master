package com.railcab.franchise.adapter.out.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;

import com.railcab.franchise.domain.audit.AuditRecorder;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.fee.FeeTerms;
import com.railcab.franchise.domain.fee.FeeValueType;
import com.railcab.franchise.domain.fee.GstTreatment;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import reactor.core.publisher.Mono;

/** The audit trail: what an event holds (changed fields only, redacted, bounded), and the outbox publisher around it. */
class CentralAuditTest {
    private static final Instant NOW = Instant.parse("2026-10-31T10:00:00Z");

    /** In-memory outbox that behaves like the table: ids unique, leases, retry times. */
    private static final class MemoryOutbox implements AuditOutbox {
        final Map<String, Entry> rows = new LinkedHashMap<>();
        final Map<String, Instant> due = new LinkedHashMap<>();
        final Map<String, Instant> created = new LinkedHashMap<>();
        boolean failOnAdd;

        @Override
        public void add(String eventId, String tenantId, String payload, Instant now) {
            if (failOnAdd) {
                throw new IllegalStateException("db down");
            }
            rows.putIfAbsent(eventId, new Entry(eventId, tenantId, payload, 0));
            due.putIfAbsent(eventId, now);
            created.putIfAbsent(eventId, now);
        }

        @Override
        public List<Entry> claim(int max, Instant now, Duration lease) {
            return rows.values().stream().filter(e -> !due.get(e.eventId()).isAfter(now)).limit(max).toList();
        }

        @Override
        public void delete(List<String> eventIds) {
            eventIds.forEach(id -> {
                rows.remove(id);
                due.remove(id);
                created.remove(id);
            });
        }

        @Override
        public void reschedule(String eventId, int attempts, Instant nextAttemptAt) {
            Entry old = rows.get(eventId);
            rows.put(eventId, new Entry(eventId, old.tenantId(), old.payload(), attempts));
            due.put(eventId, nextAttemptAt);
        }

        @Override
        public long count() {
            return rows.size();
        }

        @Override
        public int deleteOldest(Instant olderThan, int max) {
            List<String> old = created.entrySet().stream().filter(e -> e.getValue().isBefore(olderThan)).limit(max).map(Map.Entry::getKey).toList();
            delete(old);
            return old.size();
        }
    }

    private final MemoryOutbox outbox = new MemoryOutbox();
    private final List<List<AuditEvent>> sent = new ArrayList<>();
    private boolean sinkFails;
    private Clock clock;
    private AuditPublisher publisher;
    private CentralAuditRecorder recorder;
    private SimpleMeterRegistry metrics;

    private static AuditProperties props(boolean enabled, String token, int maxRows) {
        return new AuditProperties(enabled, "http://audit", token, maxRows, 1, 2, 2000, 3000, 2, 5, 60000, 2000, 10000);
    }

    @BeforeEach
    void setUp() {
        clock = Clock.fixed(NOW, ZoneOffset.UTC);
        metrics = new SimpleMeterRegistry();
        publisher = new AuditPublisher(props(true, "token", 100), outbox, events -> {
            if (sinkFails) {
                throw new IllegalStateException("audit down");
            }
            sent.add(events);
        }, clock, metrics);
        recorder = new CentralAuditRecorder(publisher, clock);
        MDC.clear();
    }

    record Snapshot(String name, BigDecimal amount, List<String> parties, Map<String, String> extra) {
    }

    @Test
    void anEventHoldsOnlyTheChangedFieldsBeforeAndAfterWithTheActionAndSubject() {
        MDC.put("correlationId", "corr-1");
        var before = new Snapshot("old", new BigDecimal("10.00"), List.of("OWNER", "PLATFORM"), Map.of("keep", "same"));
        var after = new Snapshot("new", new BigDecimal("10.00"), List.of("OWNER", "AGENT"), Map.of("keep", "same"));

        AuditEvent event = recorder.toEvent(new AuditRecorder.Change("org-a", "admin-1", "fee_schedule updated", "Fee Schedule", "fee-1", before, after));

        assertThat(event.eventType()).isEqualTo("DOMAIN");
        assertThat(event.sourceService()).isEqualTo("rider-franchise");
        assertThat(event.feature()).isEqualTo("franchise");
        assertThat(event.tenantId()).isEqualTo("org-a");
        assertThat(event.userId()).isEqualTo("admin-1");
        assertThat(event.correlationId()).isEqualTo("corr-1");
        assertThat(event.subjectType()).isEqualTo("FEE_SCHEDULE");
        assertThat(event.subjectId()).isEqualTo("fee-1");
        assertThat(event.reasonCode()).isEqualTo("FEE_SCHEDULE_UPDATED");
        assertThat(event.occurredAt()).isEqualTo(NOW);
        assertThat(event.details()).containsEntry("action", "fee_schedule updated").containsEntry("before.name", "old").containsEntry("after.name", "new")
                .containsEntry("before.parties.1", "PLATFORM").containsEntry("after.parties.1", "AGENT")
                .doesNotContainKeys("before.amount", "after.amount", "before.keep", "after.extra.keep");
    }

    @Test
    void aCreationHasOnlyAfterValuesAndSecretsAndContactsAreMaskedAndLongValuesCut() {
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("apiKey", "super-secret");
        after.put("note", "mail me at a.b@example.com or call +91 98765 43210");
        after.put("long", "x".repeat(900));
        after.put("nothing", null);

        AuditEvent event = recorder.toEvent(new AuditRecorder.Change("org-a", "admin-1", "PAYOUT_RULE_CREATED", "PAYOUT_RULE", "r1", null, after));

        assertThat(event.details()).containsEntry("after.apiKey", "***");
        assertThat(event.details().get("after.note").toString()).doesNotContain("example.com").doesNotContain("98765").contains("***");
        assertThat(event.details().get("after.long").toString()).hasSize(500);
        assertThat(event.details()).doesNotContainKey("after.nothing");
        assertThat(event.details().keySet()).noneMatch(k -> k.startsWith("before."));
    }

    @Test
    void detailsAreCappedAtTwentyAndBadSubjectsAreDroppedRatherThanRejected() {
        Map<String, Object> many = new LinkedHashMap<>();
        for (int i = 0; i < 40; i++) {
            many.put("field" + i, "value" + i);
        }

        AuditEvent event = recorder.toEvent(new AuditRecorder.Change(" ", null, "???", "a b/c", "id with spaces", null, many));

        assertThat(event.details()).hasSize(20);
        assertThat(event.tenantId()).isNull();
        assertThat(event.userId()).isNull();
        assertThat(event.reasonCode()).isNull();
        assertThat(event.subjectType()).isEqualTo("A_B_C");
        assertThat(event.subjectId()).isNull();
        assertThat(CentralAuditRecorder.upperSnake("x".repeat(100), 10)).hasSize(10);
        assertThat(CentralAuditRecorder.subjectId("x".repeat(129))).isNull();
        assertThat(CentralAuditRecorder.flatten(null)).isEmpty();
    }

    @Test
    void anEntityRecordWithMoneyAndEnumsIsFlattenedToText() {
        var terms = new FeeTerms(FeeValueType.FIXED, new BigDecimal("100000"), null, null, null, null, GstTreatment.INCLUSIVE, 1800);

        Map<String, String> flat = CentralAuditRecorder.flatten(terms);

        assertThat(flat).containsEntry("feeType", "FIXED").containsEntry("fixedAmount", "100000.00").containsEntry("gstTreatment", "INCLUSIVE")
                .containsEntry("gstRateBp", "1800").doesNotContainKey("percentageBp");
        assertThat(CommissionParty.valueOf("TAX")).isNotNull();
    }

    @Test
    void recordingStoresTheEventInTheOutboxAndNeverThrowsWhenTheOutboxFails() {
        recorder.record(new AuditRecorder.Change("org-a", "admin-1", "COMMISSION_PLAN_CREATED", "COMMISSION_PLAN", "p1", null, Map.of("a", "1")));
        assertThat(outbox.rows).hasSize(1);
        assertThat(outbox.rows.values().iterator().next().payload()).contains("COMMISSION_PLAN_CREATED").contains("2026-10-31T10:00:00Z");

        outbox.failOnAdd = true;
        assertThatCode(() -> recorder.record(new AuditRecorder.Change("org-a", "admin-1", "X", "X", "x", null, Map.of("a", "1")))).doesNotThrowAnyException();
        assertThat(metrics.counter(AuditConstants.METRIC_INSERT_FAILED).count()).isEqualTo(1.0);
        assertThatCode(() -> recorder.record(new AuditRecorder.Change("org-a", "admin-1", "X", "X", "x", null, new Object() { }))).doesNotThrowAnyException();
    }

    @Test
    void whenPublishingIsDisabledEventsAreDroppedAndNothingIsPushed() {
        AuditPublisher off = new AuditPublisher(props(false, "token", 100), outbox, sent::add, clock, metrics);

        off.publish(new AuditEvent("e1", "DOMAIN", NOW, "s", null, null, null, null, null, "t", null, null, null, Map.of()));
        off.publish(null);
        off.flush();

        assertThat(outbox.rows).isEmpty();
        assertThat(sent).isEmpty();
    }

    @Test
    void flushPushesDueRowsInBatchesAndRemovesThemOnlyAfterTheyWereAccepted() {
        for (int i = 0; i < 5; i++) {
            recorder.record(new AuditRecorder.Change("org-a", "admin-1", "FEE_SCHEDULE_CREATED", "FEE_SCHEDULE", "f" + i, null, Map.of("a", "1")));
        }

        publisher.flush();

        assertThat(sent).hasSize(3);
        assertThat(sent.get(0)).hasSize(2);
        assertThat(sent.stream().mapToInt(List::size).sum()).isEqualTo(5);
        assertThat(sent.get(0).get(0).details()).containsEntry("action", "FEE_SCHEDULE_CREATED");
        assertThat(outbox.rows).isEmpty();
    }

    @Test
    void aFailedPushKeepsTheRowsAndRetriesThemLaterWithBackoff() {
        recorder.record(new AuditRecorder.Change("org-a", "admin-1", "A", "A", "a", null, Map.of("a", "1")));
        sinkFails = true;

        publisher.flush();

        assertThat(outbox.rows).hasSize(1);
        assertThat(outbox.rows.values().iterator().next().attempts()).isEqualTo(1);
        String id = outbox.rows.keySet().iterator().next();
        assertThat(outbox.due.get(id)).isEqualTo(NOW.plusMillis(2000));
        assertThat(metrics.counter(AuditConstants.METRIC_SEND_FAILED).count()).isEqualTo(1.0);

        publisher.flush();
        assertThat(sent).isEmpty();
        assertThat(outbox.rows.values().iterator().next().attempts()).isEqualTo(1);

        outbox.reschedule(id, 4, NOW);
        sinkFails = true;
        publisher.flush();
        assertThat(outbox.due.get(id)).isEqualTo(NOW.plusMillis(10000));
        sinkFails = false;
        outbox.due.put(id, NOW);
        publisher.flush();
        assertThat(sent).hasSize(1);
        assertThat(outbox.rows).isEmpty();
    }

    @Test
    void withoutAServiceTokenNothingIsPushedButTheOutboxStillFills() {
        AuditPublisher noToken = new AuditPublisher(props(true, "", 100), outbox, sent::add, clock, metrics);
        noToken.publish(new AuditEvent("e1", "DOMAIN", NOW, "s", null, null, null, null, null, "t", null, null, null, Map.of()));

        noToken.flush();

        assertThat(outbox.rows).hasSize(1);
        assertThat(sent).isEmpty();
    }

    @Test
    void anUnreadableRowIsDroppedSoItCannotBlockTheQueue() {
        outbox.add("bad", "org-a", "{not json", NOW);
        recorder.record(new AuditRecorder.Change("org-a", "admin-1", "A", "A", "a", null, Map.of("a", "1")));

        publisher.flush();

        assertThat(outbox.rows).isEmpty();
        assertThat(sent).hasSize(1);
        assertThat(metrics.counter(AuditConstants.METRIC_DROPPED, "reason", "unreadable").count()).isEqualTo(1.0);
    }

    @Test
    void anOverfullOutboxDropsOnlyRowsPastTheRetention() {
        AuditPublisher tiny = new AuditPublisher(props(true, "", 1), outbox, sent::add, clock, metrics);
        outbox.add("old-1", "t", "{}", NOW.minus(Duration.ofHours(5)));
        outbox.add("old-2", "t", "{}", NOW.minus(Duration.ofHours(4)));
        outbox.add("fresh", "t", "{}", NOW);

        tiny.flush();

        assertThat(outbox.rows.keySet()).containsExactly("fresh");
        assertThat(metrics.counter(AuditConstants.METRIC_DROPPED, "reason", "retention").count()).isEqualTo(2.0);
        assertThat(metrics.counter(AuditConstants.METRIC_OVERFLOW).count()).isEqualTo(1.0);

        outbox.add("fresh-2", "t", "{}", NOW);
        tiny.flush();
        assertThat(outbox.rows.keySet()).containsExactly("fresh", "fresh-2");
    }

    @Test
    void theHttpSinkPostsTheBatchWithTheServiceTokenAndThrowsWhenTheAuditServiceRefuses() {
        AtomicReference<ClientRequest> seen = new AtomicReference<>();
        AtomicReference<HttpStatus> answer = new AtomicReference<>(HttpStatus.ACCEPTED);
        WebClient client = WebClient.builder().baseUrl("http://audit").exchangeFunction(request -> {
            seen.set(request);
            return Mono.just(ClientResponse.create(answer.get()).build());
        }).build();
        HttpAuditSink sink = new HttpAuditSink(client, new ResilientCaller("audit-test", ResilienceProfile.defaults().withMaxAttempts(1)), "svc-token");

        sink.send(List.of(new AuditEvent("e1", "DOMAIN", NOW, "s", null, null, null, null, null, "t", null, null, null, Map.of())));

        assertThat(seen.get().url().getPath()).isEqualTo("/api/v1/audit/internal/events");
        assertThat(seen.get().headers().getFirst("X-Rider-Service-Token")).isEqualTo("svc-token");
        assertThat(seen.get().method().name()).isEqualTo("POST");

        answer.set(HttpStatus.INTERNAL_SERVER_ERROR);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> sink.send(List.of())).isInstanceOf(RuntimeException.class);
    }

    @Test
    void redactionMasksSecretKeysAndContactsInText() {
        assertThat(AuditRedactor.isSecretKey("refreshToken")).isTrue();
        assertThat(AuditRedactor.isSecretKey("cardNumber")).isTrue();
        assertThat(AuditRedactor.isSecretKey("name")).isFalse();
        assertThat(AuditRedactor.isSecretKey(null)).isFalse();
        assertThat(AuditRedactor.redactValue("password", "x")).isEqualTo("***");
        assertThat(AuditRedactor.redactValue("name", null)).isNull();
        assertThat(AuditRedactor.text(null)).isNull();
        assertThat(AuditRedactor.text("hello")).isEqualTo("hello");
    }
}
