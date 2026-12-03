package com.rider.dispatchservice.client;

import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import com.rider.dispatchservice.client.dto.FranchiseSubscriptionStatus;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The Franchise subscription-status client against a real HTTP server: request shape, envelope and outages. */
class FranchiseServiceClientTest {

    private MockWebServer server;
    private FranchiseServiceClient client;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        WebClient webClient = WebClient.builder().baseUrl(server.url(ClientConstants.FRANCHISE_API_BASE).toString()).build();
        client = new FranchiseServiceClient(webClient, new ResilientCaller("franchise-test", ResilienceProfile.defaults()
                .withCallTimeout(Duration.ofSeconds(2)).withMaxAttempts(1).withBreaker(100, 50, 99f, Duration.ofSeconds(30))));
    }

    @AfterEach
    void tearDown() throws Exception {
        server.shutdown();
    }

    private static MockResponse json(int code, String body) {
        return new MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body);
    }

    @Test
    void readsTheStatusOfTheDriverInTheirOrganization() throws Exception {
        server.enqueue(json(200, "{\"success\":true,\"responseObject\":{\"required\":true,\"active\":false,"
                + "\"validUntil\":\"2026-10-31T18:30:00Z\",\"blockedReason\":\"DUES_LIMIT\",\"extra\":1}}"));

        FranchiseSubscriptionStatus status = client.subscriptionStatus("drv-1", "org-a");

        assertThat(status.required()).isTrue();
        assertThat(status.active()).isFalse();
        assertThat(status.allowsWork()).isFalse();
        assertThat(status.validUntil()).isEqualTo(Instant.parse("2026-10-31T18:30:00Z"));
        assertThat(status.blockedReason()).isEqualTo("DUES_LIMIT");
        RecordedRequest request = server.takeRequest();
        assertThat(request.getPath()).isEqualTo("/api/v1/franchise/internal/drivers/drv-1/subscription-status?tenantId=org-a");
    }

    @Test
    void anAnswerWithoutABodyOrARefusalIsUnavailable() {
        server.enqueue(json(200, "{\"success\":true}"));
        assertThatThrownBy(() -> client.subscriptionStatus("drv-1", "org-a")).isInstanceOf(DownstreamUnavailableException.class);

        server.enqueue(json(400, "{\"success\":false}"));
        assertThatThrownBy(() -> client.subscriptionStatus("drv-1", "org-a")).isInstanceOf(DownstreamUnavailableException.class);

        server.enqueue(json(503, "{}"));
        assertThatThrownBy(() -> client.subscriptionStatus("drv-1", "org-a")).isInstanceOf(DownstreamUnavailableException.class);
    }
}
