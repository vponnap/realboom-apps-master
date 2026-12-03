package com.rider.dispatchservice.client;

import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import com.railcab.resilient.TenantIdPropagation;
import com.rider.dispatchservice.client.dto.PricingGeoZone;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The Pricing geo-zone client against a real HTTP server: request shape, envelope, retries and outages. */
class PricingServiceClientTest {

    private MockWebServer server;
    private PricingServiceClient client;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        WebClient webClient = WebClient.builder()
                .baseUrl(server.url(ClientConstants.PRICING_API_BASE).toString())
                .filter(TenantIdPropagation.filter())
                .build();
        client = new PricingServiceClient(webClient, new ResilientCaller("pricing-test", ResilienceProfile.defaults()
                .withCallTimeout(Duration.ofSeconds(2))
                .withMaxAttempts(2)
                .withBreaker(100, 50, 99f, Duration.ofSeconds(30))));
    }

    @AfterEach
    void tearDown() throws Exception {
        MDC.clear();
        server.shutdown();
    }

    private static MockResponse json(String body) {
        return new MockResponse().setHeader("Content-Type", "application/json").setBody(body);
    }

    @Test
    void readsTheZonesOfTheCityForTheGivenOrganization() throws Exception {
        // a request organization on the thread must not replace the ride's own
        MDC.put(TenantIdPropagation.MDC_KEY, "org-other");
        server.enqueue(json("{\"status\":true,\"object\":[{\"id\":\"z1\",\"name\":\"Airport\",\"zoneType\":\"AIRPORT\","
                + "\"city\":\"HYD\",\"polygonCoordinates\":[[1.0,2.0],[1.0,3.0],[2.0,3.0]],\"queueEnabled\":true,"
                + "\"active\":true,\"pickupFee\":50}],\"errorMsg\":null}"));

        List<PricingGeoZone> zones = client.findGeoZones("HYD", "org-a");

        assertThat(zones).singleElement().satisfies(z -> {
            assertThat(z.id()).isEqualTo("z1");
            assertThat(z.queueEnabled()).isTrue();
            assertThat(z.polygonCoordinates()).hasSize(3).first().isEqualTo(List.of(1.0, 2.0));
        });
        RecordedRequest request = server.takeRequest();
        assertThat(request.getMethod()).isEqualTo("GET");
        assertThat(request.getPath()).isEqualTo("/api/v1/internal/pricing/geo-zones?cityCode=HYD");
        assertThat(request.getHeader("X-Tenant-Id")).isEqualTo("org-a");
    }

    @Test
    void withoutCityOrOrganization_sendsNeither() throws Exception {
        server.enqueue(json("{\"status\":true,\"object\":null}"));

        assertThat(client.findGeoZones(null, " ")).isEmpty();
        RecordedRequest request = server.takeRequest();
        assertThat(request.getPath()).isEqualTo("/api/v1/internal/pricing/geo-zones");
        assertThat(request.getHeader("X-Tenant-Id")).isNull();
    }

    @Test
    void aTransientFailureIsRetried() {
        server.enqueue(new MockResponse().setResponseCode(503));
        server.enqueue(json("{\"status\":true,\"object\":[]}"));

        assertThat(client.findGeoZones("HYD", "org-a")).isEmpty();
        assertThat(server.getRequestCount()).isEqualTo(2);
    }

    @Test
    void anOutageIsUnavailableNeverAnEmptyList() {
        server.enqueue(new MockResponse().setResponseCode(503));
        server.enqueue(new MockResponse().setResponseCode(503));

        assertThatThrownBy(() -> client.findGeoZones("HYD", "org-a"))
                .isInstanceOf(DownstreamUnavailableException.class);
    }

    @Test
    void aRejectionIsUnavailableToo() {
        server.enqueue(new MockResponse().setResponseCode(404));

        assertThatThrownBy(() -> client.findGeoZones("HYD", "org-a"))
                .isInstanceOf(DownstreamUnavailableException.class)
                .satisfies(e -> assertThat(((DownstreamUnavailableException) e).downstream())
                        .isEqualTo(ClientConstants.PRICING_DOWNSTREAM));
        assertThat(server.getRequestCount()).isEqualTo(1);
    }
}
