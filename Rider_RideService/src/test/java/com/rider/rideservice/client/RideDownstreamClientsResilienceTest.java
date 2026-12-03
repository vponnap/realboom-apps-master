package com.rider.rideservice.client;

import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import com.rider.rideservice.client.dto.PricingEstimateRequest;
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

/** Pricing / Location / Dispatch clients against a real HTTP server: retry, no silent swallowing, 4xx handling. */
class RideDownstreamClientsResilienceTest {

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

    private static PricingEstimateRequest estimateRequest() {
        return new PricingEstimateRequest(1.0, 2.0, 3.0, 4.0, 5.0, 6.0, "AUTO", null, null, "c1", null);
    }

    @Test
    void route_retriesOn503ThenSucceeds() {
        server.enqueue(new MockResponse().setResponseCode(503));
        server.enqueue(json("{\"status\":true,\"object\":{\"distanceKm\":4.5,\"durationMinutes\":12.0}}"));
        var client = new LocationServiceClient(webClient, caller("location-test", 2));

        var route = client.getRoute(1.0, 2.0, 3.0, 4.0);

        assertThat(route).isPresent();
        assertThat(route.get().distanceKm()).isEqualTo(4.5);
        assertThat(server.getRequestCount()).isEqualTo(2);
    }

    @Test
    void route_outageIsNotSwallowedAsEmpty() {
        server.enqueue(new MockResponse().setResponseCode(503));
        server.enqueue(new MockResponse().setResponseCode(503));
        var client = new LocationServiceClient(webClient, caller("location-test", 2));

        assertThatThrownBy(() -> client.getRoute(1.0, 2.0, 3.0, 4.0))
                .isInstanceOf(DownstreamUnavailableException.class);
    }

    @Test
    void route_breakerOpensUnderRepeatedFailures_andShortCircuits() {
        var tripping = new ResilientCaller("location-trip", ResilienceProfile.defaults()
                .withCallTimeout(Duration.ofSeconds(2)).withMaxAttempts(1)
                .withBreaker(4, 4, 50f, Duration.ofSeconds(30)));
        var client = new LocationServiceClient(webClient, tripping);
        for (int i = 0; i < 4; i++) {
            server.enqueue(new MockResponse().setResponseCode(503));
            assertThatThrownBy(() -> client.getRoute(1.0, 2.0, 3.0, 4.0))
                    .isInstanceOf(DownstreamUnavailableException.class);
        }
        int before = server.getRequestCount();

        assertThatThrownBy(() -> client.getRoute(1.0, 2.0, 3.0, 4.0))
                .isInstanceOfSatisfying(DownstreamUnavailableException.class,
                        e -> assertThat(e.reason()).isEqualTo(DownstreamUnavailableException.Reason.CIRCUIT_OPEN));
        assertThat(server.getRequestCount()).isEqualTo(before);
    }

    @Test
    void estimate_retriesOn503ThenSucceeds() {
        server.enqueue(new MockResponse().setResponseCode(503));
        server.enqueue(json("{\"status\":true,\"object\":{\"total\":123.5}}"));
        var client = new PricingServiceClient(webClient, caller("pricing-test", 2));

        assertThat(client.estimate(estimateRequest()).estimatedFare()).isEqualByComparingTo("123.5");
        assertThat(server.getRequestCount()).isEqualTo(2);
    }

    @Test
    void estimate_persistent503BecomesDownstreamUnavailable() {
        server.enqueue(new MockResponse().setResponseCode(503));
        server.enqueue(new MockResponse().setResponseCode(503));
        var client = new PricingServiceClient(webClient, caller("pricing-test", 2));

        assertThatThrownBy(() -> client.estimate(estimateRequest())).isInstanceOf(DownstreamUnavailableException.class);
    }

    @Test
    void driverSummary_404IsEmptyAndNotRetried() {
        server.enqueue(new MockResponse().setResponseCode(404));
        var client = new DispatchServiceClient(webClient, caller("dispatch-test", 3));

        assertThat(client.getDriverSummary("d1")).isEmpty();
        assertThat(server.getRequestCount()).isEqualTo(1);
    }

    @Test
    void driverSummary_outageIsNotSwallowedAsEmpty() {
        server.enqueue(new MockResponse().setResponseCode(503));
        server.enqueue(new MockResponse().setResponseCode(503));
        var client = new DispatchServiceClient(webClient, caller("dispatch-test", 2));

        assertThatThrownBy(() -> client.getDriverSummary("d1")).isInstanceOf(DownstreamUnavailableException.class);
    }

    @Test
    void correlationIdFromMdcIsForwarded() throws Exception {
        MDC.put(CorrelationIdPropagation.MDC_KEY, "corr-9");
        server.enqueue(json("{\"status\":true,\"object\":{\"total\":1.0}}"));

        new PricingServiceClient(webClient, caller("pricing-test", 1)).estimate(estimateRequest());

        assertThat(server.takeRequest().getHeader(CorrelationIdPropagation.HEADER)).isEqualTo("corr-9");
    }

    @Test
    void longPickupFee_postsTheRequestAndUnwrapsTheEnvelope() throws Exception {
        server.enqueue(json("{\"status\":true,\"object\":{\"fee\":40.0,\"freeKm\":3,\"perKmFee\":10,\"maxFee\":50}}"));
        var client = new PricingServiceClient(webClient, caller("pricing-fee-test", 1));

        var answer = client.longPickupFee(new com.rider.rideservice.client.dto.LongPickupFeeRequest("HYD", "AUTO", 7.0));

        assertThat(answer.fee().value()).isEqualByComparingTo("40.0");
        assertThat(answer.maxFee().value()).isEqualByComparingTo("50");
        var recorded = server.takeRequest();
        assertThat(recorded.getPath()).isEqualTo("/api/v1" + PricingClientConstants.LONG_PICKUP_FEE_PATH);
        assertThat(recorded.getBody().readUtf8())
                .contains("\"cityCode\":\"HYD\"", "\"vehicleType\":\"AUTO\"", "\"pickupDistanceKm\":7.0");
    }

    @Test
    void waitingRate_getsTheCityAndVehicleTypeAndUnwrapsTheEnvelope() throws Exception {
        server.enqueue(json("{\"status\":true,\"object\":{\"waitingChargePerMin\":1.5,\"cityCode\":\"HYD\",\"vehicleType\":\"AUTO\"}}"));
        server.enqueue(json("{\"status\":true,\"object\":null}"));
        var client = new PricingServiceClient(webClient, caller("pricing-wait-test", 1));

        var answer = client.waitingRate("HYD", "AUTO");
        assertThat(answer.waitingChargePerMin()).isEqualByComparingTo("1.5");
        assertThat(server.takeRequest().getPath())
                .isEqualTo("/api/v1" + PricingClientConstants.WAITING_RATE_PATH + "?vehicleType=AUTO&cityCode=HYD");

        assertThat(client.waitingRate(null, "AUTO")).isNull();
        assertThat(server.takeRequest().getPath())
                .isEqualTo("/api/v1" + PricingClientConstants.WAITING_RATE_PATH + "?vehicleType=AUTO");
    }

    @Test
    void waitingRate_outageIsNotSwallowed() {
        server.enqueue(new MockResponse().setResponseCode(503));
        server.enqueue(new MockResponse().setResponseCode(503));
        var client = new PricingServiceClient(webClient, caller("pricing-wait-outage-test", 2));

        assertThatThrownBy(() -> client.waitingRate("HYD", "AUTO")).isInstanceOf(DownstreamUnavailableException.class);
    }

    @Test
    void longPickupFee_outageIsNotSwallowed() {
        server.enqueue(new MockResponse().setResponseCode(503));
        server.enqueue(new MockResponse().setResponseCode(503));
        var client = new PricingServiceClient(webClient, caller("pricing-fee-outage-test", 2));

        assertThatThrownBy(() -> client.longPickupFee(
                new com.rider.rideservice.client.dto.LongPickupFeeRequest("HYD", "AUTO", 7.0)))
                .isInstanceOf(DownstreamUnavailableException.class);
    }

    @Test
    void estimate_readsTheNewCityAndZoneFields() {
        server.enqueue(json("{\"status\":true,\"object\":{\"total\":99.0,\"cityCode\":\"HYD\",\"pickupAllowed\":false,"
                + "\"pickupZoneId\":\"z1\",\"zonePickupFee\":20.0,\"longPickupFeeMax\":50.0,\"unknownField\":1}}"));
        var client = new PricingServiceClient(webClient, caller("pricing-fields-test", 1));

        var estimate = client.estimate(estimateRequest());

        assertThat(estimate.cityCode()).isEqualTo("HYD");
        assertThat(estimate.pickupRefused()).isTrue();
        assertThat(estimate.pickupZoneId()).isEqualTo("z1");
        assertThat(estimate.zonePickupFee().value()).isEqualByComparingTo("20.0");
        assertThat(estimate.longPickupFeeMax().value()).isEqualByComparingTo("50.0");
        assertThat(estimate.serviceable()).isNull();
    }
}
