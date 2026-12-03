package com.rider.locationservice.maps.route;

import com.rider.locationservice.maps.GoogleMapsProperties;
import com.rider.locationservice.maps.MapsProperties;
import com.rider.locationservice.maps.RouteProperties;
import io.github.resilience4j.bulkhead.BulkheadRegistry;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import com.rider.locationservice.maps.dto.RouteResponse;
import com.rider.locationservice.shared.exception.LocationServiceException;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.RecordedRequest;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;

import java.io.IOException;
import java.time.Clock;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/** OSRM and Google route providers parsed against a local mock server, plus the haversine helper. */
class RouteProvidersTest {

    private MockWebServer server;
    private OsrmRouteProvider osrm;
    private GoogleRoutesRouteProvider google;
    private CircuitBreakerRegistry breakers;
    private GoogleMapsProperties googleProperties;

    @BeforeEach
    void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        String base = server.url("/").toString().replaceAll("/$", "");
        MapsProperties mp = new MapsProperties();
        mp.setOsrmBaseUrl(base);
        GoogleMapsProperties gp = new GoogleMapsProperties();
        gp.setBaseUrl(base);
        gp.setApiKey("k");
        breakers = CircuitBreakerRegistry.ofDefaults();
        RouteProperties rp = new RouteProperties();
        rp.setCallTimeoutMs(500);
        RouteCallGuard guard = new RouteCallGuard(breakers, BulkheadRegistry.ofDefaults(), rp);
        osrm = new OsrmRouteProvider(mp, WebClient.create(), guard);
        googleProperties = gp;
        google = new GoogleRoutesRouteProvider(gp, WebClient.create(), guard, osrm, Clock.systemUTC());
    }

    @AfterEach
    void tearDown() throws IOException {
        server.shutdown();
    }

    private void json(String body) {
        server.enqueue(new MockResponse().setHeader("Content-Type", "application/json").setBody(body));
    }

    @Test
    void osrmParsesDistanceDurationAndGeometry() throws Exception {
        json("{\"code\":\"Ok\",\"routes\":[{\"distance\":12345,\"duration\":600,\"geometry\":{\"coordinates\":[[78.1,17.1],[78.2,17.2],[5]]}}]}");

        RouteResponse r = osrm.route(17.1, 78.1, 17.2, 78.2);

        assertThat(r.getDistanceKm()).isEqualTo(12.35);
        assertThat(r.getDurationMinutes()).isEqualTo(10.0);
        assertThat(r.getGeometry()).hasSize(2);
        assertThat(r.getGeometry().get(0).getLatitude()).isEqualTo(17.1);
        assertThat(r.getGeometry().get(0).getLongitude()).isEqualTo(78.1);
        assertThat(server.takeRequest().getPath()).contains("/route/v1/driving/78.1,17.1;78.2,17.2").contains("overview=full");
    }

    @Test
    void osrmNoRouteIsReportedNotEstimated() {
        json("{\"code\":\"NoRoute\",\"routes\":[]}");

        assertThatThrownBy(() -> osrm.route(1.0, 1.0, 2.0, 2.0)).isInstanceOf(LocationServiceException.class)
                .hasMessageContaining("No route");
    }

    @Test
    void osrmNoRouteCodeEvenWithRoutesIsRejected() {
        json("{\"code\":\"NoRoute\",\"routes\":[{\"distance\":1,\"duration\":1}]}");

        assertThatThrownBy(() -> osrm.route(1.0, 1.0, 2.0, 2.0)).isInstanceOf(LocationServiceException.class);
    }

    @Test
    void osrmFallsBackToHaversineWhenProviderIsDown() {
        server.enqueue(new MockResponse().setResponseCode(500));

        RouteResponse r = osrm.route(0.0, 0.0, 0.0, 1.0);

        assertThat(r.getDistanceKm()).isEqualTo(111.19);
        assertThat(r.getGeometry()).isEmpty();
    }

    @Test
    void googleParsesDistanceDurationAndDecodesPolyline() throws Exception {
        // Documented example polyline: (38.5,-120.2), (40.7,-120.95), (43.252,-126.453)
        String polyline = "_p~iF~ps|U_ulLnnqC_mqNvxq`@";
        json("{\"routes\":[{\"distanceMeters\":3000,\"duration\":\"180s\","
                + "\"polyline\":{\"encodedPolyline\":\"" + polyline.replace("\\", "\\\\") + "\"}}]}");

        RouteResponse r = google.route(1.0, 2.0, 3.0, 4.0);

        assertThat(r.getDistanceKm()).isEqualTo(3.0);
        assertThat(r.getDurationMinutes()).isEqualTo(3.0);
        assertThat(r.getGeometry()).hasSize(3);
        assertThat(r.getGeometry().get(0).getLatitude()).isCloseTo(38.5, within(1e-6));
        assertThat(r.getGeometry().get(0).getLongitude()).isCloseTo(-120.2, within(1e-6));
        assertThat(r.getGeometry().get(2).getLatitude()).isCloseTo(43.252, within(1e-6));
    }

    @Test
    void googleSendsAPostWithTheKeyFieldMaskAndWaypointsInTheHeadersAndBody() throws Exception {
        json("{\"routes\":[{\"distanceMeters\":10,\"duration\":\"1s\"}]}");

        google.route(1.5, 2.5, 3.5, 4.5);

        RecordedRequest request = server.takeRequest();
        assertThat(request.getMethod()).isEqualTo("POST");
        assertThat(request.getPath()).isEqualTo("/directions/v2:computeRoutes");
        assertThat(request.getHeader("X-Goog-Api-Key")).isEqualTo("k");
        assertThat(request.getHeader("X-Goog-FieldMask")).isEqualTo("routes.distanceMeters,routes.duration,routes.polyline.encodedPolyline");
        String body = request.getBody().readUtf8();
        assertThat(body).contains("\"latitude\":1.5").contains("\"longitude\":2.5").contains("\"latitude\":3.5")
                .contains("\"travelMode\":\"DRIVE\"").contains("\"routingPreference\":\"TRAFFIC_UNAWARE\"");
    }

    @Test
    void googleReadsFractionalDurationsAndEstimatesAMissingOneFromTheDistance() {
        json("{\"routes\":[{\"distanceMeters\":1000,\"duration\":\"90.5s\"}]}");
        assertThat(google.route(1.0, 2.0, 3.0, 4.0).getDurationMinutes()).isEqualTo(1.51);

        json("{\"routes\":[{\"distanceMeters\":4900,\"duration\":\"1234s\"}]}");
        assertThat(google.route(1.0, 2.0, 3.0, 4.0).getDurationMinutes()).isEqualTo(20.57);

        // No duration for a 1 km trip: estimated at city speed, never "0 min".
        json("{\"routes\":[{\"distanceMeters\":1000}]}");
        assertThat(google.route(1.0, 2.0, 3.0, 4.0).getDurationMinutes()).isEqualTo(2.0);
    }

    @Test
    void googleDurationParsingToleratesOddValues() {
        assertThat(GoogleRoutesRouteProvider.parseDurationSeconds("165s")).isEqualTo(165.0);
        assertThat(GoogleRoutesRouteProvider.parseDurationSeconds(" 12 ")).isEqualTo(12.0);
        assertThat(GoogleRoutesRouteProvider.parseDurationSeconds("abc")).isZero();
        assertThat(GoogleRoutesRouteProvider.parseDurationSeconds(null)).isZero();
    }

    @Test
    void osrmEstimatesAMissingDurationFromTheDistance() {
        json("{\"code\":\"Ok\",\"routes\":[{\"distance\":3000,\"duration\":0}]}");

        assertThat(osrm.route(17.1, 78.1, 17.2, 78.2, false).getDurationMinutes()).isEqualTo(6.0);
    }

    @Test
    void googleWithoutPolylineHasEmptyGeometry() {
        json("{\"routes\":[{\"distanceMeters\":0,\"duration\":\"0s\"}]}");

        RouteResponse r = google.route(1.0, 2.0, 3.0, 4.0);

        assertThat(r.getGeometry()).isEmpty();
        assertThat(r.getDistanceKm()).isZero();
    }

    @Test
    void googleWithNoRoutesIsAnsweredByOsrm() throws Exception {
        json("{}");
        json("{\"code\":\"Ok\",\"routes\":[{\"distance\":4900,\"duration\":720,\"geometry\":{\"coordinates\":[[78.1,17.1],[78.15,17.15],[78.2,17.2]]}}]}");

        RouteResponse r = google.route(17.1, 78.1, 17.2, 78.2);

        assertThat(r.getDistanceKm()).isEqualTo(4.9);
        assertThat(r.getDurationMinutes()).isEqualTo(12.0);
        assertThat(r.getGeometry()).hasSize(3);
        assertThat(r.isEstimated()).isFalse();
        assertThat(server.takeRequest().getPath()).isEqualTo("/directions/v2:computeRoutes");
        assertThat(server.takeRequest().getPath()).startsWith("/route/v1/driving/");
    }

    @Test
    void googleAndOsrmBothWithoutARouteIsReported() {
        json("{\"routes\":[]}");
        json("{\"code\":\"NoRoute\",\"routes\":[]}");

        assertThatThrownBy(() -> google.route(1.0, 2.0, 3.0, 4.0)).isInstanceOf(LocationServiceException.class);
    }

    @Test
    void googleFallsBackToOsrmWhenTheKeyIsRefused() {
        server.enqueue(new MockResponse().setResponseCode(403).setBody("{\"error\":{\"status\":\"PERMISSION_DENIED\"}}"));
        json("{\"code\":\"Ok\",\"routes\":[{\"distance\":2000,\"duration\":300,\"geometry\":{\"coordinates\":[[0,0],[1,0]]}}]}");

        RouteResponse r = google.route(0.0, 0.0, 0.0, 1.0);

        assertThat(r.getDistanceKm()).isEqualTo(2.0);
        assertThat(r.getDurationMinutes()).isEqualTo(5.0);
        assertThat(r.getGeometry()).hasSize(2);
    }

    @Test
    void googleWithoutAKeyGoesStraightToOsrm() throws Exception {
        googleProperties.setApiKey(" ");
        json("{\"code\":\"Ok\",\"routes\":[{\"distance\":2000,\"duration\":300}]}");

        assertThat(google.route(0.0, 0.0, 0.0, 1.0, false).getDistanceKm()).isEqualTo(2.0);
        assertThat(server.getRequestCount()).isEqualTo(1);
        assertThat(server.takeRequest().getPath()).startsWith("/route/v1/driving/");
    }

    @Test
    void googleAndOsrmBothDownIsTheStraightLineEstimate() {
        server.enqueue(new MockResponse().setResponseCode(502));
        server.enqueue(new MockResponse().setResponseCode(502));

        RouteResponse r = google.route(0.0, 0.0, 0.0, 1.0);

        assertThat(r.getDistanceKm()).isEqualTo(111.19);
        assertThat(r.getDurationMinutes()).isEqualTo(222.39);
    }

    @Test
    void osrmSummaryAsksForNoGeometry() throws Exception {
        json("{\"code\":\"Ok\",\"routes\":[{\"distance\":2000,\"duration\":120}]}");

        RouteResponse r = osrm.route(17.1, 78.1, 17.2, 78.2, false);

        assertThat(r.getDistanceKm()).isEqualTo(2.0);
        assertThat(r.getDurationMinutes()).isEqualTo(2.0);
        assertThat(r.getGeometry()).isEmpty();
        assertThat(r.isEstimated()).isFalse();
        String path = server.takeRequest().getPath();
        assertThat(path).contains("overview=false").doesNotContain("geometries");
    }

    @Test
    void googleSummaryAsksForNoPolyline() throws Exception {
        json("{\"routes\":[{\"distanceMeters\":1000,\"duration\":\"60s\"}]}");

        RouteResponse r = google.route(1.0, 2.0, 3.0, 4.0, false);

        assertThat(r.getDistanceKm()).isEqualTo(1.0);
        assertThat(server.takeRequest().getHeader("X-Goog-FieldMask")).isEqualTo("routes.distanceMeters,routes.duration");
    }

    @Test
    void fallbackEstimateIsMarkedEstimated() {
        server.enqueue(new MockResponse().setResponseCode(500));

        assertThat(osrm.route(0.0, 0.0, 0.0, 1.0, false).isEstimated()).isTrue();
    }

    @Test
    void slowProviderIsCutAtTheCallTimeoutAndEstimated() {
        server.enqueue(new MockResponse().setHeader("Content-Type", "application/json")
                .setBody("{\"code\":\"Ok\",\"routes\":[{\"distance\":1,\"duration\":1}]}")
                .setHeadersDelay(3, TimeUnit.SECONDS));

        long start = System.nanoTime();
        RouteResponse r = osrm.route(0.0, 0.0, 0.0, 1.0, false);
        long tookMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);

        assertThat(r.isEstimated()).isTrue();
        assertThat(tookMs).isLessThan(2500);
    }

    @Test
    void openBreakerSkipsTheProviderAndEstimates() {
        CircuitBreaker breaker = breakers.circuitBreaker("osrmRoute");
        breaker.transitionToOpenState();

        RouteResponse r = osrm.route(0.0, 0.0, 0.0, 1.0, false);

        assertThat(r.isEstimated()).isTrue();
        assertThat(r.getDistanceKm()).isEqualTo(111.19);
        assertThat(server.getRequestCount()).isZero();
    }

    @Test
    void providerFailuresAreRecordedByTheBreaker() {
        server.enqueue(new MockResponse().setResponseCode(500));
        server.enqueue(new MockResponse().setResponseCode(500));
        server.enqueue(new MockResponse().setResponseCode(500));

        osrm.route(0.0, 0.0, 0.0, 1.0);
        google.route(0.0, 0.0, 0.0, 1.0); // Google fails, then its OSRM fallback fails too

        assertThat(breakers.circuitBreaker("osrmRoute").getMetrics().getNumberOfFailedCalls()).isEqualTo(2);
        assertThat(breakers.circuitBreaker("googleRoute").getMetrics().getNumberOfFailedCalls()).isEqualTo(1);
    }

    @Test
    void routeMathRoundsAndMeasures() {
        assertThat(RouteMath.round(1.2149)).isEqualTo(1.21);
        assertThat(RouteMath.haversineKm(10, 10, 10, 10)).isZero();
        assertThat(RouteMath.haversineKm(0, 0, 0, 1)).isCloseTo(111.19, within(0.01));
    }
}
