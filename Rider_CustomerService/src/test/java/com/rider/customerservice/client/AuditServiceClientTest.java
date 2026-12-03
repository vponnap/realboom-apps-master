package com.rider.customerservice.client;

import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import com.rider.customerservice.admin.audit.AdminAuditEvent;
import com.rider.customerservice.config.AuditPublishProperties;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/** The audit publisher posts one DOMAIN event, and never lets a failure escape into the business action. */
class AuditServiceClientTest {

    private MockWebServer server;
    private WebClient webClient;
    private final AuditPublishProperties props = new AuditPublishProperties();

    @BeforeEach
    void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        webClient = WebClient.builder().baseUrl(server.url("/").toString()).build();
    }

    @AfterEach
    void tearDown() throws Exception {
        server.shutdown();
    }

    private AuditServiceClient client() {
        ResilientCaller caller = new ResilientCaller("audit", ResilienceProfile.defaults()
                .withCallTimeout(Duration.ofSeconds(2)).withMaxAttempts(2)
                .withBreaker(100, 50, 99f, Duration.ofSeconds(30)));
        return new AuditServiceClient(webClient, caller, props);
    }

    private static AdminAuditEvent event() {
        return new AdminAuditEvent("CUSTOMER_BLOCK", "admin-1", "SUPER_ADMIN", "c1", "POST",
                "/api/v1/customer/admin/customers/{customerId}/block", Instant.parse("2026-10-09T10:00:00Z"), "corr-1",
                Map.of("reason", "abuse", "beforeStatus", "ACTIVE", "afterStatus", "SUSPENDED"));
    }

    @Test
    void postsOneDomainEventToIngestEndpoint() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json").setBody("{}"));

        client().publish(event());

        RecordedRequest request = server.takeRequest();
        assertThat(request.getPath()).isEqualTo("/api/v1/audit/internal/events");
        String body = request.getBody().readUtf8();
        assertThat(body).contains("\"eventType\":\"DOMAIN\"", "\"userId\":\"admin-1\"", "\"userType\":\"STAFF\"",
                "\"sourceService\":\"rider-customer\"", "\"beforeStatus\":\"ACTIVE\"", "\"correlationId\":\"corr-1\"");
    }

    @Test
    void downstreamFailureIsSwallowed() {
        server.enqueue(new MockResponse().setResponseCode(503));
        server.enqueue(new MockResponse().setResponseCode(503));
        assertThatCode(() -> client().publish(event())).doesNotThrowAnyException();
    }

    @Test
    void disabledSkipsTheCall() {
        props.setEnabled(false);
        client().publish(event());
        assertThat(server.getRequestCount()).isZero();
    }

    @Test
    void carriesTheOrganizationOfTheRecord() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json").setBody("{}"));
        AdminAuditEvent base = event();

        client().publish(new AdminAuditEvent(base.action(), base.actorUserId(), base.actorRole(), base.entityId(),
                base.httpMethod(), base.pathTemplate(), base.occurredAt(), base.correlationId(), base.details(), "org-a"));

        assertThat(server.takeRequest().getBody().readUtf8()).contains("\"tenantId\":\"org-a\"");
    }

    @Test
    void omitsTenantIdWhenTheRecordHasNone() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json").setBody("{}"));

        client().publish(event());

        assertThat(server.takeRequest().getBody().readUtf8()).doesNotContain("tenantId");
    }
}
