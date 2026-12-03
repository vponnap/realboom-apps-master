package com.railcab.config.qa.adapter.out.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.config.qa.config.QaAuditProperties;
import com.railcab.config.qa.config.QaAuditResilienceConfig;
import com.railcab.config.qa.domain.QaStudioAssertion;
import com.railcab.config.qa.domain.QaStudioAudit.Action;
import com.railcab.config.qa.domain.QaStudioCase;
import com.railcab.configtest.support.MutableClock;
import com.sun.net.httpserver.HttpServer;

/** The audit events of the Test Case Studio: the summary of a case, the log line, and the call to the audit service. */
class QaStudioAuditPublisherTest {

    private static final Instant T = Instant.parse("2026-10-26T10:00:00Z");
    private static final ObjectMapper JSON = new ObjectMapper();

    private HttpServer server;
    private final List<String> bodies = new CopyOnWriteArrayList<>();
    private final List<String> tokens = new CopyOnWriteArrayList<>();
    private final List<String> paths = new CopyOnWriteArrayList<>();

    @AfterEach
    void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    private static QaStudioCase studioCase(String name, boolean enabled, String body, String path) {
        return new QaStudioCase("case-1", 7, name, "d", "uam", "users", "SMOKE", enabled, "QA_ADMIN", "POST", path, Map.of("a", "1"),
                Map.of(), body, List.of(new QaStudioAssertion("STATUS", null, null, List.of(200))), 3L, "creator", T, "editor", T);
    }

    private int start(int status) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            paths.add(exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath());
            tokens.add(String.valueOf(exchange.getRequestHeaders().getFirst("X-Rider-Service-Token")));
            bodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(status, -1);
            exchange.close();
        });
        server.start();
        return server.getAddress().getPort();
    }

    private static QaStudioAuditPublisher publisher(boolean enabled, String baseUrl, String token) {
        QaAuditProperties props = new QaAuditProperties(enabled, baseUrl, Duration.ofSeconds(2));
        return new QaStudioAuditPublisher(props, token, new QaAuditResilienceConfig().qaAuditResilientCaller(props), new MutableClock(T));
    }

    // ---- the summary ----

    @Test
    void theSummaryDescribesTheRequestWithoutCarryingTheBody() {
        QaStudioCase c = studioCase("Pay money", true, "{\"secret\":\"never in the audit\"}", "/api/v1/wallet/pay");
        String summary = QaStudioAuditSummary.of(c);
        assertThat(summary).contains("name=Pay money", "module=uam", "enabled=true", "suite=SMOKE", "auth=QA_ADMIN", "POST /api/v1/wallet/pay",
                "assertions=1", "bodyBytes=31", "query=1", "headers=0");
        assertThat(summary).doesNotContain("never in the audit");
        assertThat(QaStudioAuditSummary.of(null)).isEmpty();
        assertThat(QaStudioAuditSummary.of(studioCase("n".repeat(150), true, null, "/api/" + "p".repeat(290)))).hasSizeLessThanOrEqualTo(480);
        assertThat(QaStudioAuditSummary.of(studioCase("No body", true, null, "/api/x"))).contains("bodyBytes=0");
    }

    @Test
    void theChangedFieldsAreNamed() {
        QaStudioCase before = studioCase("Pay money", true, null, "/api/v1/a");
        assertThat(QaStudioAuditSummary.changed(before, before)).isEmpty();
        assertThat(QaStudioAuditSummary.changed(before, studioCase("Pay more", false, "{}", "/api/v1/b"))).isEqualTo("name,enabled,path,body");
        QaStudioCase other = new QaStudioCase("case-1", 7, "Pay money", "other", "wallet", "x", "REGRESSION", true, "NONE", "PUT", "/api/v1/a",
                Map.of(), Map.of("X", "y"), null, List.of(new QaStudioAssertion("MAX_TIME_MS", null, null, 5)), 3L, "c", T, "e", T);
        assertThat(QaStudioAuditSummary.changed(before, other)).isEqualTo("description,module,subModule,suite,auth,method,query,headers,assertions");
        assertThat(QaStudioAuditSummary.changed(null, before)).isEmpty();
        assertThat(QaStudioAuditSummary.changed(before, null)).isEmpty();
    }

    // ---- publishing ----

    @Test
    void whenSwitchedOffNothingIsSentAndNothingFails() throws Exception {
        int port = start(200);
        QaStudioAuditPublisher off = publisher(false, "http://127.0.0.1:" + port, "token");
        assertThatCode(() -> off.record(Action.CREATED, "u", null, studioCase("Pay money", true, null, "/api/x"))).doesNotThrowAnyException();
        assertThat(bodies).isEmpty();
    }

    @Test
    void whenSwitchedOnADomainEventIsSentWithTheServiceToken() throws Exception {
        int port = start(200);
        QaStudioAuditPublisher on = publisher(true, "http://127.0.0.1:" + port + "/", "service-token-1");
        QaStudioCase before = studioCase("Pay money", false, null, "/api/v1/a");
        QaStudioCase after = studioCase("Pay money", true, null, "/api/v1/a");
        on.record(Action.ENABLED, "user-9", before, after);
        assertThat(paths).containsExactly("POST /api/v1/audit/internal/events");
        assertThat(tokens).containsExactly("service-token-1");
        JsonNode event = JSON.readTree(bodies.get(0)).get("events").get(0);
        assertThat(event.get("eventType").asText()).isEqualTo("DOMAIN");
        assertThat(event.get("sourceService").asText()).isEqualTo("rider-config");
        assertThat(event.get("userId").asText()).isEqualTo("user-9");
        assertThat(event.get("subjectType").asText()).isEqualTo("QA_STUDIO_CASE");
        assertThat(event.get("subjectId").asText()).isEqualTo("case-1");
        assertThat(event.get("reasonCode").asText()).isEqualTo("ENABLED");
        assertThat(event.get("occurredAt").asText()).isEqualTo("2026-10-26T10:00:00Z");
        assertThat(event.get("eventId").asText()).matches("^[A-Za-z0-9_-]{8,64}$");
        JsonNode details = event.get("details");
        assertThat(details.get("tcId").asText()).isEqualTo("ROU_ST_007");
        assertThat(details.get("changed").asText()).isEqualTo("enabled");
        assertThat(details.get("before").asText()).contains("enabled=false");
        assertThat(details.get("after").asText()).contains("enabled=true");
        assertThat(details.size()).isLessThanOrEqualTo(20);
        details.fields().forEachRemaining(f -> assertThat(f.getValue().asText().length()).isLessThanOrEqualTo(500));
    }

    @Test
    void aDeletionIsDescribedByTheCaseItWas() throws Exception {
        int port = start(200);
        publisher(true, "http://127.0.0.1:" + port, "t").record(Action.DELETED, "u", studioCase("Pay money", true, null, "/api/x"), null);
        JsonNode event = JSON.readTree(bodies.get(0)).get("events").get(0);
        assertThat(event.get("reasonCode").asText()).isEqualTo("DELETED");
        assertThat(event.get("subjectId").asText()).isEqualTo("case-1");
        assertThat(event.get("details").get("after").asText()).isEmpty();
        assertThat(event.get("details").get("before").asText()).contains("name=Pay money");
    }

    @Test
    void aFailureOfTheAuditServiceNeverFailsTheChange() throws Exception {
        int port = start(500);
        QaStudioAuditPublisher on = publisher(true, "http://127.0.0.1:" + port, "t");
        assertThatCode(() -> on.record(Action.UPDATED, "u", studioCase("A", true, null, "/api/x"), studioCase("B", true, null, "/api/x")))
                .doesNotThrowAnyException();
        assertThat(bodies).isNotEmpty();
        int closed = start(200);
        server.stop(0);
        assertThatCode(() -> publisher(true, "http://127.0.0.1:" + closed, "t").record(Action.CREATED, "u", null, studioCase("A", true, null, "/api/x")))
                .doesNotThrowAnyException();
    }

    @Test
    void switchedOnWithoutAServiceTokenNothingIsSent() throws Exception {
        int port = start(200);
        for (String token : new String[] {"", null, "  "}) {
            publisher(true, "http://127.0.0.1:" + port, token).record(Action.CREATED, "u", null, studioCase("A", true, null, "/api/x"));
        }
        assertThat(bodies).isEmpty();
    }

    // ---- settings ----

    @Test
    void theAddressIsRequiredWhenSwitchedOn() {
        assertThat(new QaAuditProperties(false, "", null).enabled()).isFalse();
        assertThatThrownBy(() -> new QaAuditProperties(true, " ", Duration.ofSeconds(1))).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("base-url");
        assertThatThrownBy(() -> new QaAuditProperties(true, "http://a", Duration.ZERO)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("timeout");
        assertThatThrownBy(() -> new QaAuditProperties(true, "http://a", null)).isInstanceOf(IllegalStateException.class);
        QaAuditProperties tiny = new QaAuditProperties(true, "http://a", Duration.ofMillis(1));
        assertThat(new QaAuditResilienceConfig().qaAuditResilientCaller(tiny).name()).isEqualTo("qa-audit");
    }
}
