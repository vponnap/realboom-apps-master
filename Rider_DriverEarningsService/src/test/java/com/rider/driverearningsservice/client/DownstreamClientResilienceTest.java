package com.rider.driverearningsservice.client;

import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import com.rider.driverearningsservice.client.dto.DriverRatingSummary;
import com.rider.driverearningsservice.client.dto.RideSummary;
import com.rider.driverearningsservice.shared.exception.ApiError;
import com.rider.driverearningsservice.shared.exception.GlobalExceptionHandler;
import com.rider.driverearningsservice.shared.exception.UpstreamServiceException;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The Customer / Ride / Dispatch clients against a real HTTP server: all three are SAFE GETs, so transient
 * failures are retried; an outage is a {@link DownstreamUnavailableException} (503) and a 4xx keeps the
 * existing {@link UpstreamServiceException} (502) path.
 */
class DownstreamClientResilienceTest {

    private static final String AUTH = "Bearer token";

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

    private static ResilientCaller caller(String name, int attempts) {
        return new ResilientCaller(name, ResilienceProfile.defaults()
                .withCallTimeout(Duration.ofSeconds(2))
                .withMaxAttempts(attempts)
                .withBreaker(100, 50, 99f, Duration.ofSeconds(30)));
    }

    private static MockResponse json(String body) {
        return new MockResponse().setHeader("Content-Type", "application/json").setBody(body);
    }

    @Test
    void rideHistory_retriesOn503ThenSucceeds_andAsksForPageOf500() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(503));
        server.enqueue(json("{\"status\":true,\"object\":{\"content\":[{\"id\":\"r1\"}]}}"));

        List<RideSummary> rides = new RideServiceClient(webClient, caller("ride", 2)).getDriverRideHistory("d1", AUTH);

        assertThat(rides).hasSize(1);
        assertThat(server.getRequestCount()).isEqualTo(2);
        server.takeRequest();
        RecordedRequest second = server.takeRequest();
        assertThat(second.getPath()).contains("size=500").contains("driverId=d1");
        assertThat(second.getHeader("Authorization")).isEqualTo(AUTH);
    }

    @Test
    void rideHistory_persistentOutageIsDownstreamUnavailable() {
        server.enqueue(new MockResponse().setResponseCode(503));
        server.enqueue(new MockResponse().setResponseCode(503));

        assertThatThrownBy(() -> new RideServiceClient(webClient, caller("ride", 2)).getDriverRideHistory("d1", AUTH))
                .isInstanceOf(DownstreamUnavailableException.class);
        assertThat(server.getRequestCount()).isEqualTo(2);
    }

    @Test
    void rideHistory_4xxKeepsUpstreamServiceExceptionAndIsNotRetried() {
        server.enqueue(new MockResponse().setResponseCode(403));

        assertThatThrownBy(() -> new RideServiceClient(webClient, caller("ride", 3)).getDriverRideHistory("d1", AUTH))
                .isInstanceOf(UpstreamServiceException.class);
        assertThat(server.getRequestCount()).isEqualTo(1);
    }

    @Test
    void rideHistory_forwardsCorrelationId() throws Exception {
        MDC.put(CorrelationIdPropagation.MDC_KEY, "corr-9");
        server.enqueue(json("{\"status\":true,\"object\":{\"content\":[]}}"));

        new RideServiceClient(webClient, caller("ride", 1)).getDriverRideHistory("d1", AUTH);

        assertThat(server.takeRequest().getHeader(CorrelationIdPropagation.HEADER)).isEqualTo("corr-9");
    }

    @Test
    void ratingSummary_retriesThenSucceeds_andOutageIsDownstreamUnavailable() {
        server.enqueue(new MockResponse().setResponseCode(502));
        server.enqueue(json("{\"averageRating\":4.5,\"totalRatings\":10}"));
        CustomerServiceClient client = new CustomerServiceClient(webClient, caller("customer", 2));

        DriverRatingSummary summary = client.getDriverRatingSummary("d1", AUTH);
        assertThat(summary).isNotNull();

        server.enqueue(new MockResponse().setResponseCode(503));
        server.enqueue(new MockResponse().setResponseCode(503));
        assertThatThrownBy(() -> client.getDriverRatingSummary("d1", AUTH))
                .isInstanceOf(DownstreamUnavailableException.class);
    }

    @Test
    void acceptanceRate_retriesThenSucceeds_andOutageIsDownstreamUnavailable() {
        server.enqueue(new MockResponse().setResponseCode(503));
        server.enqueue(json("{\"status\":true,\"object\":{\"acceptanceRate\":87.5}}"));
        DispatchServiceClient client = new DispatchServiceClient(webClient, caller("dispatch", 2));

        assertThat(client.getAcceptanceRate("d1")).isEqualTo(87.5);

        server.enqueue(new MockResponse().setResponseCode(503));
        server.enqueue(new MockResponse().setResponseCode(503));
        assertThatThrownBy(() -> client.getAcceptanceRate("d1")).isInstanceOf(DownstreamUnavailableException.class);
    }

    @Test
    void handler_mapsDownstreamUnavailableTo503_andUpstreamStays502() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();

        ResponseEntity<ApiError> unavailable = handler.handleDownstreamUnavailable(
                new DownstreamUnavailableException("ride-service", DownstreamUnavailableException.Reason.TIMEOUT, null));
        ResponseEntity<ApiError> upstream = handler.handleUpstreamServiceException(new UpstreamServiceException("bad"));

        assertThat(unavailable.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(unavailable.getHeaders().getFirst("Retry-After")).isEqualTo("5");
        assertThat(upstream.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
    }
}
