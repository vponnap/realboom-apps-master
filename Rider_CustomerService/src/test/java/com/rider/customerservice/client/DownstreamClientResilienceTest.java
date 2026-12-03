package com.rider.customerservice.client;

import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import com.rider.customerservice.client.dto.DmsDocumentResponse;
import com.rider.customerservice.client.dto.RideDetailResponse;
import com.rider.customerservice.shared.exception.ApiError;
import com.rider.customerservice.shared.exception.GlobalExceptionHandler;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The Ride / Payment / UAM / DMS clients against a real HTTP server: which calls are retried, which are not,
 * and how an outage surfaces (fail-closed for the Ride guard, degraded-empty for UAM, never fake data).
 */
class DownstreamClientResilienceTest {

    private static final String AUTH = "Bearer token";
    private static final String ACTIVE_FALSE = "{\"status\":true,\"object\":{\"hasActiveRide\":false}}";

    private MockWebServer server;
    private WebClient webClient;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        webClient = WebClient.builder()
                .baseUrl(server.url("/api/v1/ride").toString())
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
    void hasActiveRide_retriesOn503ThenSucceeds() {
        server.enqueue(new MockResponse().setResponseCode(503));
        server.enqueue(json("{\"status\":true,\"object\":{\"hasActiveRide\":true,\"rideId\":\"r1\"}}"));

        assertThat(new RideServiceClient(webClient, caller("ride", 3)).hasActiveRide("c1")).isTrue();
        assertThat(server.getRequestCount()).isEqualTo(2);
    }

    @Test
    void hasActiveRide_sendsTheServiceTokenSoRideAcceptsTheCustomerIdParameter() throws Exception {
        server.enqueue(json(ACTIVE_FALSE));

        assertThat(new RideServiceClient(webClient, caller("ride", 1), "svc-token").hasActiveRide("c1")).isFalse();

        RecordedRequest request = server.takeRequest();
        assertThat(request.getHeader("X-Rider-Service-Token")).isEqualTo("svc-token");
        assertThat(request.getPath()).contains("customerId=c1");
    }

    @Test
    void hasActiveRide_withoutAConfiguredTokenSendsNoServiceHeader() throws Exception {
        server.enqueue(json(ACTIVE_FALSE));

        new RideServiceClient(webClient, caller("ride", 1), " ").hasActiveRide("c1");

        assertThat(server.takeRequest().getHeader("X-Rider-Service-Token")).isNull();
    }

    @Test
    void hasActiveRide_persistentOutageIsDownstreamUnavailableNeverFalse() {
        for (int i = 0; i < 3; i++) {
            server.enqueue(new MockResponse().setResponseCode(503));
        }

        assertThatThrownBy(() -> new RideServiceClient(webClient, caller("ride", 3)).hasActiveRide("c1"))
                .isInstanceOf(DownstreamUnavailableException.class);
        assertThat(server.getRequestCount()).isEqualTo(3);
    }

    @Test
    void hasActiveRide_4xxKeepsIntegrationExceptionAndIsNotRetried() {
        server.enqueue(new MockResponse().setResponseCode(400));

        assertThatThrownBy(() -> new RideServiceClient(webClient, caller("ride", 3)).hasActiveRide("c1"))
                .isInstanceOf(RideServiceClient.RideServiceIntegrationException.class);
        assertThat(server.getRequestCount()).isEqualTo(1);
    }

    @Test
    void hasActiveRide_forwardsCorrelationId() throws Exception {
        MDC.put(CorrelationIdPropagation.MDC_KEY, "corr-1");
        server.enqueue(json(ACTIVE_FALSE));

        new RideServiceClient(webClient, caller("ride", 1)).hasActiveRide("c1");

        RecordedRequest request = server.takeRequest();
        assertThat(request.getHeader(CorrelationIdPropagation.HEADER)).isEqualTo("corr-1");
    }

    @Test
    void getRide_retriesAndParses_andOutageIsDownstreamUnavailable() {
        server.enqueue(new MockResponse().setResponseCode(502));
        server.enqueue(json("{\"id\":\"r1\",\"status\":\"COMPLETED\"}"));
        RideServiceClient client = new RideServiceClient(webClient, caller("ride", 2));

        RideDetailResponse ride = client.getRide("r1", AUTH);
        assertThat(ride.status()).isEqualTo("COMPLETED");

        server.enqueue(new MockResponse().setResponseCode(503));
        server.enqueue(new MockResponse().setResponseCode(503));
        assertThatThrownBy(() -> client.getRide("r1", AUTH)).isInstanceOf(DownstreamUnavailableException.class);
    }

    @Test
    void uamFetchMyAccount_parsesAccount() {
        server.enqueue(json("{\"responseObject\":{\"fullName\":{\"firstName\":\"Nagi\",\"lastName\":\"Reddy\"},"
                + "\"email\":\"n@example.com\",\"phoneNumber\":{\"number\":\"9705154914\"}}}"));

        Optional<UamServiceClient.UamAccount> account =
                new UamServiceClient(webClient, caller("uam", 1)).fetchMyAccount(AUTH);

        assertThat(account).contains(new UamServiceClient.UamAccount("Nagi Reddy", "n@example.com", "9705154914"));
    }

    @Test
    void uamFetchMyAccount_outageDegradesToEmptyAfterRetries() {
        server.enqueue(new MockResponse().setResponseCode(503));
        server.enqueue(new MockResponse().setResponseCode(503));

        assertThat(new UamServiceClient(webClient, caller("uam", 2)).fetchMyAccount(AUTH)).isEmpty();
        assertThat(server.getRequestCount()).isEqualTo(2);
    }

    @Test
    void uamFetchMyAccount_401IsEmptyAndNotRetried() {
        server.enqueue(new MockResponse().setResponseCode(401));

        assertThat(new UamServiceClient(webClient, caller("uam", 3)).fetchMyAccount(AUTH)).isEmpty();
        assertThat(server.getRequestCount()).isEqualTo(1);
    }

    @Test
    void dmsUpload_isNeverRetried_andOutageIsDownstreamUnavailable() {
        server.enqueue(new MockResponse().setResponseCode(503));
        server.enqueue(new MockResponse().setResponseCode(503));
        DmsServiceClient client = new DmsServiceClient(webClient, caller("dms", 3));
        MockMultipartFile file = new MockMultipartFile("file", "p.png", "image/png", new byte[]{1, 2, 3});

        assertThatThrownBy(() -> client.uploadProfilePhoto("c1", file)).isInstanceOf(DownstreamUnavailableException.class);
        assertThat(server.getRequestCount()).isEqualTo(1);
    }

    @Test
    void dmsList_isRetried() {
        server.enqueue(new MockResponse().setResponseCode(503));
        server.enqueue(json("{\"success\":true,\"responseObject\":[{\"id\":\"d1\",\"ownerId\":\"c1\"}]}"));

        List<DmsDocumentResponse> docs = new DmsServiceClient(webClient, caller("dms", 2)).listProfilePhotos("c1");

        assertThat(docs).hasSize(1);
        assertThat(server.getRequestCount()).isEqualTo(2);
    }

    @Test
    void handler_mapsDownstreamUnavailableTo503() {
        ResponseEntity<ApiError> response = new GlobalExceptionHandler().handleDownstreamUnavailable(
                new DownstreamUnavailableException("ride-service", DownstreamUnavailableException.Reason.TIMEOUT, null));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getHeaders().getFirst("Retry-After")).isEqualTo("5");
    }
}
