package com.rider.rideservice.client;

import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import com.rider.rideservice.client.dto.DriverPosition;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Location's internal driver-position read: the ride's organization is sent, 404 is "none", an outage is not swallowed. */
class LocationDriverPositionClientTest {

    private MockWebServer server;
    private LocationServiceClient client;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        WebClient webClient = WebClient.builder().baseUrl(server.url("/api/v1").toString()).build();
        client = new LocationServiceClient(webClient, new ResilientCaller("location-position-test",
                ResilienceProfile.defaults().withCallTimeout(Duration.ofSeconds(15)).withMaxAttempts(2)
                        .withBreaker(100, 50, 99f, Duration.ofSeconds(30))));
    }

    @AfterEach
    void tearDown() throws Exception {
        server.shutdown();
    }

    private static MockResponse json(int code, String body) {
        return new MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body);
    }

    @Test
    void readsThePosition_asTheRidesOrganization() throws Exception {
        server.enqueue(json(200, "{\"status\":true,\"object\":{\"driverId\":\"d1\",\"lat\":12.5,\"lng\":77.5,\"timestampMs\":99}}"));

        assertThat(client.getDriverPosition("d1", "org-a")).contains(new DriverPosition("d1", 12.5, 77.5, 99L));

        RecordedRequest sent = server.takeRequest(1, TimeUnit.SECONDS);
        assertThat(sent.getMethod()).isEqualTo("GET");
        assertThat(sent.getPath()).isEqualTo("/api/v1/internal/location/drivers/d1/position");
        assertThat(sent.getHeader("X-Tenant-Id")).isEqualTo("org-a");
    }

    @Test
    void aLegacyRideWithoutOrganization_sendsNoTenantHeader() throws Exception {
        server.enqueue(json(200, "{\"status\":true,\"object\":{\"driverId\":\"d1\",\"lat\":1,\"lng\":2,\"timestampMs\":3}}"));

        client.getDriverPosition("d1", null);

        assertThat(server.takeRequest(1, TimeUnit.SECONDS).getHeader("X-Tenant-Id")).isNull();
    }

    @Test
    void notFound_otherClientErrors_andAnEmptyEnvelope_meanNoPosition() {
        server.enqueue(json(404, "{\"status\":false,\"errorMsg\":\"none\"}"));
        server.enqueue(json(400, "{\"status\":false}"));
        server.enqueue(json(200, "{\"status\":true,\"object\":null}"));
        server.enqueue(json(200, "{\"status\":true,\"object\":{\"driverId\":\"d1\",\"lat\":null,\"lng\":2,\"timestampMs\":3}}"));

        assertThat(client.getDriverPosition("d1", "org-a")).isEmpty();
        assertThat(client.getDriverPosition("d1", "org-a")).isEmpty();
        assertThat(client.getDriverPosition("d1", "org-a")).isEmpty();
        assertThat(client.getDriverPosition("d1", "org-a")).isEmpty();
    }

    @Test
    void anOutage_isRetriedOnce_thenSurfacesAsDownstreamUnavailable() {
        server.enqueue(new MockResponse().setResponseCode(503));
        server.enqueue(new MockResponse().setResponseCode(503));

        assertThatThrownBy(() -> client.getDriverPosition("d1", "org-a"))
                .isInstanceOf(DownstreamUnavailableException.class);
        assertThat(server.getRequestCount()).isEqualTo(2);
    }
}
