package com.rider.locationservice.location.heartbeat;

import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DispatchDriverStatusClientTest {

    private MockWebServer server;
    private WebClient webClient;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        webClient = WebClient.builder()
                .baseUrl(server.url("/api/v1").toString())
                .filter(CorrelationIdPropagation.filter())
                .build();
    }

    @AfterEach
    void tearDown() throws Exception {
        MDC.clear();
        server.shutdown();
    }

    private static ResilientCaller caller(int attempts) {
        return new ResilientCaller("dispatch-test", ResilienceProfile.defaults()
                .withCallTimeout(Duration.ofSeconds(2))
                .withMaxAttempts(attempts)
                .withBreaker(100, 50, 99f, Duration.ofSeconds(30)));
    }

    private static MockResponse json(String body) {
        return new MockResponse().setHeader("Content-Type", "application/json").setBody(body);
    }

    @Test
    void retriesOn503ThenReturnsTheOutcome() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(503));
        server.enqueue(json("{\"driverId\":\"d1\",\"outcome\":\"MARKED_OFFLINE\"}"));
        var client = new DispatchDriverStatusClient(webClient, caller(2));

        assertThat(client.markOfflineIfAvailable("d1")).isEqualTo(StaleDriverOutcome.MARKED_OFFLINE);
        assertThat(server.getRequestCount()).isEqualTo(2);
        assertThat(server.takeRequest().getPath()).endsWith("/internal/drivers/d1/stale-offline");
    }

    @Test
    void persistentOutageSurfacesAsDownstreamUnavailable() {
        server.enqueue(new MockResponse().setResponseCode(503));
        server.enqueue(new MockResponse().setResponseCode(503));
        var client = new DispatchDriverStatusClient(webClient, caller(2));

        assertThatThrownBy(() -> client.markOfflineIfAvailable("d1")).isInstanceOf(DownstreamUnavailableException.class);
    }

    @Test
    void clientErrorIsUnavailableOutcomeAndNotRetried() {
        server.enqueue(new MockResponse().setResponseCode(403));
        var client = new DispatchDriverStatusClient(webClient, caller(3));

        assertThat(client.markOfflineIfAvailable("d1")).isEqualTo(StaleDriverOutcome.UNAVAILABLE);
        assertThat(server.getRequestCount()).isEqualTo(1);
    }

    @Test
    void openBreakerShortCircuitsWithoutHittingDispatch() {
        var tripping = new ResilientCaller("dispatch-trip", ResilienceProfile.defaults()
                .withCallTimeout(Duration.ofSeconds(2)).withMaxAttempts(1)
                .withBreaker(4, 4, 50f, Duration.ofSeconds(30)));
        var client = new DispatchDriverStatusClient(webClient, tripping);
        for (int i = 0; i < 4; i++) {
            server.enqueue(new MockResponse().setResponseCode(503));
            assertThatThrownBy(() -> client.markOfflineIfAvailable("d1"))
                    .isInstanceOf(DownstreamUnavailableException.class);
        }
        int before = server.getRequestCount();

        assertThatThrownBy(() -> client.markOfflineIfAvailable("d1"))
                .isInstanceOfSatisfying(DownstreamUnavailableException.class,
                        e -> assertThat(e.reason()).isEqualTo(DownstreamUnavailableException.Reason.CIRCUIT_OPEN));
        assertThat(server.getRequestCount()).isEqualTo(before);
    }

    @Test
    void correlationIdFromMdcIsForwarded() throws Exception {
        MDC.put(CorrelationIdPropagation.MDC_KEY, "corr-7");
        server.enqueue(json("{\"driverId\":\"d1\",\"outcome\":\"ACTIVE\"}"));

        new DispatchDriverStatusClient(webClient, caller(1)).markOfflineIfAvailable("d1");

        assertThat(server.takeRequest().getHeader(CorrelationIdPropagation.HEADER)).isEqualTo("corr-7");
    }
}
