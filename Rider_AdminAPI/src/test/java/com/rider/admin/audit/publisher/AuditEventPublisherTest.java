package com.rider.admin.audit.publisher;

import com.rider.admin.audit.outbox.AuditOutboxConstants;
import com.rider.admin.audit.outbox.AuditOutboxEntry;
import com.rider.admin.audit.outbox.AuditOutboxProperties;
import com.rider.admin.audit.outbox.AuditOutboxRepository;
import com.rider.admin.audit.service.AuditService;
import com.rider.admin.integration.resilience.DownstreamDefaults;
import com.rider.admin.testsupport.StubWebClient;
import com.rider.admin.testsupport.StubWebClient.Reply;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AuditEventPublisherTest {

    private static final Instant T0 = Instant.parse("2026-06-15T10:00:00Z");

    private final MeterRegistry registry = new SimpleMeterRegistry();
    private final MutableClock clock = new MutableClock(T0);
    private final FakeOutbox outbox = new FakeOutbox();

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @SuppressWarnings("unchecked")
    private AuditEventPublisher publisher(StubWebClient stub, AuditOutboxProperties props) {
        ObjectProvider<MeterRegistry> meters = mock(ObjectProvider.class);
        when(meters.getIfAvailable()).thenReturn(registry);
        return new AuditEventPublisher(stub.client(), StubWebClient.callers().get(DownstreamDefaults.AUDIT),
                outbox, props, clock, meters);
    }

    private AuditEventPublisher publisher(StubWebClient stub) {
        return publisher(stub, AuditOutboxProperties.defaults());
    }

    private static Map<String, Object> event(int n) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("eventId", "evt-" + String.format("%08d", n));
        m.put("eventType", "DOMAIN");
        m.put("tenantId", "org-a");
        return m;
    }

    @Test
    void publishWritesADurableRowWithTenantAndDueNow() {
        AuditEventPublisher p = publisher(StubWebClient.always(Reply.ok("{}")));

        assertThat(p.publish(event(1))).isTrue();

        AuditOutboxEntry row = outbox.rows.get("evt-00000001");
        assertThat(row.getTenantId()).isEqualTo("org-a");
        assertThat(row.getPayloadJson()).contains("evt-00000001");
        assertThat(row.getCreatedAt()).isEqualTo(T0);
        assertThat(row.getNextAttemptAt()).isEqualTo(T0);
        assertThat(p.pending()).isEqualTo(1);
    }

    @Test
    void drainPostsTheBatchToTheInternalIngestAndDeletesRowsAfterSuccess() {
        StubWebClient stub = StubWebClient.always(Reply.ok("{}"));
        AuditEventPublisher p = publisher(stub);
        p.publish(event(1));
        p.publish(event(2));

        p.flush();

        assertThat(stub.last()).isEqualTo("POST /api/v1/audit/internal/events");
        assertThat(stub.bodyOf(stub.seen().get(0))).contains("evt-00000001").contains("evt-00000002").contains("\"events\"");
        assertThat(outbox.rows).isEmpty();
        assertThat(registry.counter(AuditOutboxConstants.DELIVERED_METRIC).count()).isEqualTo(2.0);
        assertThat(outbox.leaseHeld()).as("lease released after the run").isFalse();
    }

    @Test
    void aSecondDrainAfterSuccessSendsNothing() {
        StubWebClient stub = StubWebClient.always(Reply.ok("{}"));
        AuditEventPublisher p = publisher(stub);
        p.publish(event(1));

        p.flush();
        p.flush();

        assertThat(stub.seen()).hasSize(1);
    }

    @Test
    void failedDeliveryKeepsRowsAndBacksOffExponentially() {
        StubWebClient stub = StubWebClient.always(new Reply(HttpStatus.SERVICE_UNAVAILABLE, "{}"));
        AuditOutboxProperties props = new AuditOutboxProperties(null, null, null, null,
                Duration.ofSeconds(10), Duration.ofSeconds(35), null);
        AuditEventPublisher p = publisher(stub, props);
        p.publish(event(1));

        assertThatCode(p::flush).doesNotThrowAnyException();
        AuditOutboxEntry row = outbox.rows.get("evt-00000001");
        assertThat(row).isNotNull();
        assertThat(row.getAttempts()).isEqualTo(1);
        assertThat(row.getNextAttemptAt()).isEqualTo(T0.plusSeconds(10));
        assertThat(row.getLastError()).isNotBlank();
        assertThat(registry.counter(AuditOutboxConstants.DELIVERY_FAILED_METRIC).count()).isEqualTo(1.0);

        // not due yet: a drain before the backoff elapses sends nothing new
        int calls = stub.seen().size();
        p.flush();
        assertThat(stub.seen()).hasSize(calls);

        clock.set(T0.plusSeconds(10));
        p.flush();
        assertThat(outbox.rows.get("evt-00000001").getAttempts()).isEqualTo(2);
        assertThat(outbox.rows.get("evt-00000001").getNextAttemptAt()).isEqualTo(T0.plusSeconds(10).plusSeconds(20));

        assertThat(p.backoff(1)).isEqualTo(Duration.ofSeconds(10));
        assertThat(p.backoff(3)).isEqualTo(Duration.ofSeconds(35));
        assertThat(p.backoff(100)).isEqualTo(Duration.ofSeconds(35));
    }

    @Test
    void recoveryAfterFailureDeliversTheRetainedRows() {
        int[] status = {503};
        StubWebClient stub = StubWebClient.routed(r -> status[0] == 200 ? Reply.ok("{}") : new Reply(HttpStatus.SERVICE_UNAVAILABLE, "{}"));
        AuditEventPublisher p = publisher(stub);
        p.publish(event(1));
        p.flush();
        assertThat(outbox.rows).hasSize(1);

        status[0] = 200;
        clock.set(T0.plus(Duration.ofHours(1)));
        p.flush();

        assertThat(outbox.rows).isEmpty();
    }

    @Test
    void anotherInstanceHoldingTheLeaseBlocksTheDrain() {
        StubWebClient stub = StubWebClient.always(Reply.ok("{}"));
        AuditEventPublisher p = publisher(stub);
        p.publish(event(1));
        outbox.leaseOwner = "other-instance";
        outbox.leaseUntil = T0.plusSeconds(30);

        p.flush();

        assertThat(stub.seen()).isEmpty();
        assertThat(outbox.rows).hasSize(1);

        clock.set(T0.plusSeconds(31)); // lease expired -> this instance takes over
        p.flush();
        assertThat(outbox.rows).isEmpty();
    }

    @Test
    void theOutboxIsBoundedAndOverflowIsRefusedLoudly() {
        AuditOutboxProperties props = new AuditOutboxProperties(2, null, null, null, null, null, null);
        AuditEventPublisher p = publisher(StubWebClient.always(Reply.ok("{}")), props);

        assertThat(p.publish(event(1))).isTrue();
        assertThat(p.publish(event(2))).isTrue();
        assertThat(p.publish(event(3))).isFalse();
        assertThat(p.publish(null)).isFalse();

        assertThat(outbox.rows).hasSize(2).doesNotContainKey("evt-00000003");
        assertThat(registry.counter(AuditOutboxConstants.OVERFLOW_METRIC).count()).isEqualTo(1.0);
    }

    @Test
    void anOutboxWriteFailureNeverThrowsAndIsCounted() {
        outbox.failSaves = true;
        AuditEventPublisher p = publisher(StubWebClient.always(Reply.ok("{}")));

        assertThat(p.publish(event(1))).isFalse();

        assertThat(registry.counter(AuditOutboxConstants.ENQUEUE_FAILED_METRIC).count()).isEqualTo(1.0);
    }

    @Test
    void rowsPastRetentionAreRemovedWithAMetricButFreshRowsStay() {
        AuditOutboxProperties props = new AuditOutboxProperties(null, Duration.ofDays(1), null, null, null, null, null);
        StubWebClient stub = StubWebClient.always(new Reply(HttpStatus.SERVICE_UNAVAILABLE, "{}"));
        AuditEventPublisher p = publisher(stub, props);
        p.publish(event(1));
        clock.set(T0.plus(Duration.ofDays(2)));
        p.publish(event(2));

        p.flush();

        assertThat(outbox.rows).containsOnlyKeys("evt-00000002");
        assertThat(registry.counter(AuditOutboxConstants.EXPIRED_METRIC).count()).isEqualTo(1.0);
    }

    @Test
    void largeBacklogsAreSentInBoundedBatches() {
        StubWebClient stub = StubWebClient.always(Reply.ok("{}"));
        AuditEventPublisher p = publisher(stub);
        for (int i = 0; i < 250; i++) p.publish(event(i));

        p.flush();

        assertThat(stub.seen()).hasSize(3);
        assertThat(outbox.rows).isEmpty();
    }

    @Test
    void anUnreadableRowIsRemovedInsteadOfBlockingTheQueue() {
        StubWebClient stub = StubWebClient.always(Reply.ok("{}"));
        AuditEventPublisher p = publisher(stub);
        AuditOutboxEntry bad = new AuditOutboxEntry();
        bad.setId("bad");
        bad.setPayloadJson("{not json");
        bad.setCreatedAt(T0);
        bad.setNextAttemptAt(T0);
        outbox.save(bad);
        p.publish(event(1));

        p.flush();

        assertThat(outbox.rows).isEmpty();
        assertThat(stub.bodyOf(stub.seen().get(0))).contains("evt-00000001").doesNotContain("bad");
    }

    @Test
    void aBrokenStoreDuringDrainNeverThrows() {
        AuditEventPublisher p = publisher(StubWebClient.always(Reply.ok("{}")));
        outbox.failReads = true;

        assertThatCode(p::flush).doesNotThrowAnyException();
        assertThat(outbox.leaseHeld()).isFalse();
    }

    @Test
    void auditServiceRedactsBeforeStoringAndCarriesTheTenant() {
        StubWebClient stub = StubWebClient.always(Reply.ok("{}"));
        AuditEventPublisher p = publisher(stub);
        AuditService service = new AuditService(p, Clock.fixed(T0, ZoneOffset.UTC));
        MDC.put("tenantId", "org-b");

        service.log("u1", "ADMIN", "driver.approve", "Driver", "d1",
                Map.of("phone", "+91 98765 43210"), Map.of("password", "hunter2", "note", "a@b.com"),
                true, null, "1.2.3.4", "req-1");

        AuditOutboxEntry row = outbox.rows.values().iterator().next();
        assertThat(row.getTenantId()).isEqualTo("org-b");
        assertThat(row.getPayloadJson()).contains("***").doesNotContain("hunter2").doesNotContain("98765").doesNotContain("a@b.com");
    }

    @Test
    void redactorMasksSecretsContactDetailsAndNormalisesSubjects() {
        Map<String, Object> out = AuditPayloadRedactor.redact(Map.of(
                "otp", "123456", "note", "mail a@b.com now", "nested", Map.of("apiKey", "k", "ok", 1),
                "list", List.of("+919876543210", "fine")));

        assertThat(out).containsEntry("otp", "***").containsEntry("note", "mail *** now");
        assertThat(out.get("nested")).isEqualTo(Map.of("apiKey", "***", "ok", 1));
        assertThat(out.get("list")).isEqualTo(List.of("***", "fine"));
        assertThat(AuditPayloadRedactor.redact(null)).isEmpty();
        assertThat(AuditPayloadRedactor.upperSnake(" driver-onboarding! ", 40)).isEqualTo("DRIVER_ONBOARDING");
        assertThat(AuditPayloadRedactor.upperSnake("!!!", 40)).isNull();
        assertThat(AuditPayloadRedactor.upperSnake("abcdef", 3)).isEqualTo("ABC");
    }

    /** Adjustable clock for backoff and retention tests. */
    private static final class MutableClock extends Clock {
        private Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        void set(Instant instant) {
            this.now = instant;
        }

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    /** In-memory port implementation with the same lease semantics as the document adapter. */
    private static final class FakeOutbox implements AuditOutboxRepository {
        final Map<String, AuditOutboxEntry> rows = new LinkedHashMap<>();
        String leaseOwner = "";
        Instant leaseUntil = Instant.EPOCH;
        boolean failSaves;
        boolean failReads;

        boolean leaseHeld() {
            return leaseUntil.isAfter(Instant.EPOCH);
        }

        @Override
        public void save(AuditOutboxEntry entry) {
            if (failSaves) throw new IllegalStateException("db down");
            rows.put(entry.getId(), entry);
        }

        @Override
        public long count() {
            if (failSaves) throw new IllegalStateException("db down");
            return rows.size();
        }

        @Override
        public List<AuditOutboxEntry> findDue(Instant now, int limit) {
            if (failReads) throw new IllegalStateException("db down");
            return rows.values().stream().filter(e -> !e.getNextAttemptAt().isAfter(now))
                    .sorted(java.util.Comparator.comparing(AuditOutboxEntry::getCreatedAt)).limit(limit)
                    .map(FakeOutbox::copy).toList();
        }

        private static AuditOutboxEntry copy(AuditOutboxEntry e) {
            AuditOutboxEntry c = new AuditOutboxEntry();
            c.setId(e.getId());
            c.setTenantId(e.getTenantId());
            c.setPayloadJson(e.getPayloadJson());
            c.setAttempts(e.getAttempts());
            c.setLastError(e.getLastError());
            c.setCreatedAt(e.getCreatedAt());
            c.setNextAttemptAt(e.getNextAttemptAt());
            return c;
        }

        @Override
        public void deleteByIds(Collection<String> ids) {
            ids.forEach(rows::remove);
        }

        @Override
        public long deleteCreatedBefore(Instant cutoff) {
            List<String> old = new ArrayList<>();
            rows.forEach((id, e) -> {
                if (e.getCreatedAt().isBefore(cutoff)) old.add(id);
            });
            old.forEach(rows::remove);
            return old.size();
        }

        @Override
        public boolean tryAcquireLease(String owner, Instant now, Instant until) {
            if (!leaseUntil.isBefore(now)) return false;
            leaseOwner = owner;
            leaseUntil = until;
            return true;
        }

        @Override
        public void releaseLease(String owner) {
            if (owner.equals(leaseOwner)) leaseUntil = Instant.EPOCH;
        }
    }
}
