package com.rider.dispatchservice.client;

import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import com.rider.dispatchservice.client.dto.RideDetails;
import com.rider.dispatchservice.shared.exception.BookingException;
import com.rider.dispatchservice.shared.exception.DmsIntegrationException;
import com.rider.dispatchservice.shared.exception.NotFoundException;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The Ride / Location / DMS clients against a real HTTP server: which calls are retried, which are
 * not, and that an outage is never presented as an empty answer.
 */
class DownstreamClientResilienceTest {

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

    /** Fast retries so the suite stays quick; breaker thresholds high enough not to trip mid-test. */
    private static ResilientCaller caller(String name, int attempts) {
        return new ResilientCaller(name, ResilienceProfile.defaults()
                .withCallTimeout(Duration.ofSeconds(2))
                .withMaxAttempts(attempts)
                .withBreaker(100, 50, 99f, Duration.ofSeconds(30)));
    }

    private static MockResponse json(String body) {
        return new MockResponse().setHeader("Content-Type", "application/json").setBody(body);
    }

    private RideServiceClient rideClient(int attempts) {
        return new RideServiceClient(webClient, caller("ride-test", attempts));
    }

    @Test
    void rideGet_retriesOn503ThenSucceeds() {
        server.enqueue(new MockResponse().setResponseCode(503));
        server.enqueue(new MockResponse().setResponseCode(503));
        server.enqueue(json("{\"id\":\"r1\",\"status\":\"SEARCHING\"}"));

        RideDetails ride = rideClient(3).getRide("r1");

        assertThat(ride.getStatus()).isEqualTo("SEARCHING");
        assertThat(server.getRequestCount()).isEqualTo(3);
    }

    @Test
    void rideGet_404IsNotFoundAndNotRetried() {
        server.enqueue(new MockResponse().setResponseCode(404));

        assertThatThrownBy(() -> rideClient(3).getRide("missing")).isInstanceOf(NotFoundException.class);
        assertThat(server.getRequestCount()).isEqualTo(1);
    }

    @Test
    void rideGet_persistent503BecomesDownstreamUnavailable() {
        for (int i = 0; i < 3; i++) {
            server.enqueue(new MockResponse().setResponseCode(503));
        }

        assertThatThrownBy(() -> rideClient(3).getRide("r1")).isInstanceOf(DownstreamUnavailableException.class);
        assertThat(server.getRequestCount()).isEqualTo(3);
    }

    @Test
    void assignDriver_secondCallFailingTransientlyIsRetriedAndConverges() throws Exception {
        server.enqueue(json("{\"status\":true}"));                       // assign-driver
        server.enqueue(new MockResponse().setResponseCode(503));          // accept, 1st attempt
        server.enqueue(json("{\"status\":true}"));                       // accept, retry

        rideClient(3).assignDriver("r1", "d1", 2.5);

        assertThat(server.getRequestCount()).isEqualTo(3);
        RecordedRequest assign = server.takeRequest();
        assertThat(assign.getPath()).endsWith("/rides/r1/assign-driver");
        assertThat(assign.getBody().readUtf8()).contains("\"driverId\":\"d1\"").contains("\"pickupDistanceKm\":2.5");
        assertThat(server.takeRequest().getPath()).endsWith("/rides/r1/accept");
        assertThat(server.takeRequest().getPath()).endsWith("/rides/r1/accept");
    }

    @Test
    void assignDriver_rideRejectionIsNotRetried() {
        server.enqueue(new MockResponse().setResponseCode(400));

        assertThatThrownBy(() -> rideClient(3).assignDriver("r1", "d1", null)).isInstanceOf(BookingException.class);
        assertThat(server.getRequestCount()).isEqualTo(1);
    }

    @Test
    void assignDriver_acceptNeverRecovering_surfacesAsUnavailableNotSilentSuccess() {
        server.enqueue(json("{\"status\":true}"));
        for (int i = 0; i < 3; i++) {
            server.enqueue(new MockResponse().setResponseCode(503));
        }

        assertThatThrownBy(() -> rideClient(3).assignDriver("r1", "d1", null))
                .isInstanceOf(DownstreamUnavailableException.class);
    }

    @Test
    void nearbyDrivers_outageIsNotTreatedAsEmpty() {
        for (int i = 0; i < 2; i++) {
            server.enqueue(new MockResponse().setResponseCode(503));
        }
        LocationServiceClient client = new LocationServiceClient(webClient, caller("location-test", 2));

        assertThatThrownBy(() -> client.findNearbyDrivers(12.9, 77.6, 5, null, null))
                .isInstanceOf(DownstreamUnavailableException.class);
    }

    @Test
    void nearbyDrivers_genuineEmptyAnswerIsEmptyList() {
        server.enqueue(json("{\"status\":true,\"object\":[]}"));
        LocationServiceClient client = new LocationServiceClient(webClient, caller("location-test", 2));

        assertThat(client.findNearbyDrivers(12.9, 77.6, 5, null, null)).isEmpty();
    }

    @Test
    void nearbyDrivers_retriesOn503ThenReturnsDrivers() {
        server.enqueue(new MockResponse().setResponseCode(503));
        server.enqueue(json("{\"status\":true,\"object\":[{\"driverId\":\"d1\",\"latitude\":12.9,"
                + "\"longitude\":77.6,\"distanceKm\":1.0}]}"));
        LocationServiceClient client = new LocationServiceClient(webClient, caller("location-test", 2));

        assertThat(client.findNearbyDrivers(12.9, 77.6, 5, null, null))
                .extracting(d -> d.getDriverId()).containsExactly("d1");
        assertThat(server.getRequestCount()).isEqualTo(2);
    }

    @Test
    void nearbyDrivers_sendsTheCandidateLimit() throws Exception {
        server.enqueue(json("{\"status\":true,\"object\":[]}"));
        LocationServiceClient client = new LocationServiceClient(webClient, caller("location-limit-test", 1));

        client.findNearbyDrivers(12.9, 77.6, 5, null, 500);

        assertThat(server.takeRequest().getPath()).contains("limit=500");
    }

    @Test
    void dmsUpload_isUnsafeAndNeverRetried() {
        server.enqueue(new MockResponse().setResponseCode(503));
        server.enqueue(json("{\"responseObject\":{}}"));
        DmsServiceClient client = new DmsServiceClient(webClient, caller("dms-test", 3));
        MockMultipartFile file = new MockMultipartFile("file", "licence.pdf", "application/pdf", new byte[]{1, 2, 3});

        assertThatThrownBy(() -> client.upload("LICENSE", "d1", file, "d1", "DRIVER"))
                .isInstanceOf(DmsIntegrationException.class);
        assertThat(server.getRequestCount()).isEqualTo(1);
    }

    @Test
    void dmsList_isSafeAndRetried() {
        server.enqueue(new MockResponse().setResponseCode(503));
        server.enqueue(json("{\"responseObject\":[]}"));
        DmsServiceClient client = new DmsServiceClient(webClient, caller("dms-test", 3));

        List<?> docs = client.list("LICENSE", "d1", "d1", "DRIVER");

        assertThat(docs).isEmpty();
        assertThat(server.getRequestCount()).isEqualTo(2);
    }

    @Test
    void correlationIdFromMdcIsForwarded() throws Exception {
        MDC.put(CorrelationIdPropagation.MDC_KEY, "corr-123");
        server.enqueue(json("{\"id\":\"r1\",\"status\":\"SEARCHING\"}"));

        rideClient(1).getRide("r1");

        assertThat(server.takeRequest().getHeader(CorrelationIdPropagation.HEADER)).isEqualTo("corr-123");
    }
}
