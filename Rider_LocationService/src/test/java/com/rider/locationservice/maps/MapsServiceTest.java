package com.rider.locationservice.maps;

import com.rider.locationservice.maps.dto.PlaceSuggestion;
import com.rider.locationservice.maps.dto.RouteResponse;
import com.rider.locationservice.maps.place.PhotonPlaceProvider;
import com.rider.locationservice.maps.route.RouteProvider;
import com.rider.locationservice.maps.route.RouteSummaryCache;
import com.rider.locationservice.shared.exception.LocationServiceException;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Photon search / reverse geocode against a local mock server; routing is delegated to the active provider. */
class MapsServiceTest {

    private static final String FEATURES = """
            {"features":[
              {"geometry":{"coordinates":[78.4,17.3]},"properties":{"name":"Charminar","town":"Hyderabad","state":"Telangana","country":"India"}},
              {"geometry":{"coordinates":[2.35,48.85]},"properties":{"name":"Louvre","city":"Paris","country":"France"}},
              {"geometry":{"coordinates":[1]},"properties":{"name":"Broken"}}
            ]}""";

    private MockWebServer server;
    private MapsProperties properties;
    private RouteProvider routeProvider;
    private RouteSummaryCache routeCache;
    private MapsService service;

    @BeforeEach
    void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        properties = new MapsProperties();
        properties.setPhotonBaseUrl(server.url("/").toString().replaceAll("/$", ""));
        routeProvider = mock(RouteProvider.class);
        routeCache = mock(RouteSummaryCache.class);
        when(routeCache.find(org.mockito.ArgumentMatchers.anyDouble(), org.mockito.ArgumentMatchers.anyDouble(),
                org.mockito.ArgumentMatchers.anyDouble(), org.mockito.ArgumentMatchers.anyDouble()))
                .thenReturn(Optional.empty());
        service = new MapsService(new PhotonPlaceProvider(properties, WebClient.create()), routeProvider, routeCache);
    }

    @AfterEach
    void tearDown() throws IOException {
        server.shutdown();
    }

    private void json(String body) {
        server.enqueue(new MockResponse().setHeader("Content-Type", "application/json").setBody(body));
    }

    @Test
    void shortOrBlankQueryReturnsEmptyWithoutCallingProvider() {
        assertThat(service.searchPlaces(null, null, null)).isEmpty();
        assertThat(service.searchPlaces("  ", null, null)).isEmpty();
        assertThat(service.searchPlaces("a", null, null)).isEmpty();
        assertThat(server.getRequestCount()).isZero();
    }

    @Test
    void searchMapsFeaturesAndSkipsMalformedGeometry() throws Exception {
        json(FEATURES);

        List<PlaceSuggestion> out = service.searchPlaces(" char ", 17.0, 78.0);

        assertThat(out).hasSize(2);
        PlaceSuggestion first = out.get(0);
        assertThat(first.getName()).isEqualTo("Charminar");
        assertThat(first.getCity()).isEqualTo("Hyderabad");
        assertThat(first.getLabel()).isEqualTo("Charminar, Hyderabad, Telangana, India");
        assertThat(first.getLatitude()).isEqualTo(17.3);
        assertThat(first.getLongitude()).isEqualTo(78.4);
        RecordedRequest req = server.takeRequest();
        assertThat(req.getPath()).contains("/api").contains("q=char").contains("limit=8").contains("lat=17.0").contains("lon=78.0");
    }

    @Test
    void searchAppliesCountryFilterCaseInsensitivelyAndFetchesMore() throws Exception {
        properties.setCountryFilter(" india ");
        json(FEATURES);

        List<PlaceSuggestion> out = service.searchPlaces("char", null, null);

        assertThat(out).extracting(PlaceSuggestion::getName).containsExactly("Charminar");
        assertThat(server.takeRequest().getPath()).contains("limit=20").doesNotContain("lat=");
    }

    @Test
    void searchCountryFilterDropsFeaturesWithoutCountry() {
        properties.setCountryFilter("India");
        json("{\"features\":[{\"geometry\":{\"coordinates\":[1,2]},\"properties\":{\"name\":\"X\"}}]}");

        assertThat(service.searchPlaces("xx", null, null)).isEmpty();
    }

    @Test
    void searchDegradesToEmptyWhenProviderFails() {
        server.enqueue(new MockResponse().setResponseCode(500));

        assertThat(service.searchPlaces("char", null, null)).isEmpty();
    }

    @Test
    void searchWithNullCountryFilterWorks() {
        properties.setCountryFilter(null);
        json(FEATURES);

        assertThat(service.searchPlaces("char", null, null)).hasSize(2);
    }

    @Test
    void reverseGeocodeBuildsLabelFromFirstFeature() {
        json(FEATURES);

        PlaceSuggestion p = service.reverseGeocode(17.3, 78.4);

        assertThat(p.getName()).isEqualTo("Charminar");
        assertThat(p.getLabel()).isEqualTo("Charminar, Hyderabad, Telangana, India");
        assertThat(p.getLatitude()).isEqualTo(17.3);
        assertThat(p.getLongitude()).isEqualTo(78.4);
    }

    @Test
    void reverseGeocodeUsesCoordinatesWhenNameMissing() {
        json("{\"features\":[{\"properties\":{\"country\":\"India\"}}]}");

        PlaceSuggestion p = service.reverseGeocode(17.3, 78.4);

        assertThat(p.getName()).isEqualTo("Near 17.3000, 78.4000");
        assertThat(p.getLabel()).isEqualTo("Near 17.3000, 78.4000, India");
    }

    @Test
    void reverseGeocodeFallsBackToCoordinatesWhenNoFeatures() {
        json("{\"features\":[]}");

        PlaceSuggestion p = service.reverseGeocode(1.5, 2.5);

        assertThat(p.getName()).isEqualTo("Near 1.5000, 2.5000");
        assertThat(p.getLabel()).isEqualTo(p.getName());
        assertThat(p.getCity()).isNull();
    }

    @Test
    void reverseGeocodeFallsBackToCoordinatesWhenProviderFails() {
        server.enqueue(new MockResponse().setResponseCode(503));

        PlaceSuggestion p = service.reverseGeocode(1.5, 2.5);

        assertThat(p.getLabel()).isEqualTo("Near 1.5000, 2.5000");
        assertThat(p.getLatitude()).isEqualTo(1.5);
    }

    @Test
    void reverseGeocodeRejectsInvalidCoordinates() {
        assertThatThrownBy(() -> service.reverseGeocode(null, 1.0)).isInstanceOf(LocationServiceException.class)
                .hasMessageContaining("required");
        assertThatThrownBy(() -> service.reverseGeocode(91.0, 1.0)).isInstanceOf(LocationServiceException.class)
                .hasMessageContaining("invalid");
        assertThatThrownBy(() -> service.reverseGeocode(0.0, 181.0)).isInstanceOf(LocationServiceException.class);
        assertThatThrownBy(() -> service.reverseGeocode(0.0, -181.0)).isInstanceOf(LocationServiceException.class);
        assertThatThrownBy(() -> service.reverseGeocode(-91.0, 0.0)).isInstanceOf(LocationServiceException.class);
        assertThat(server.getRequestCount()).isZero();
    }

    @Test
    void routeDelegatesToActiveProvider() {
        RouteResponse expected = RouteResponse.builder().distanceKm(1.0).build();
        when(routeProvider.route(1.0, 2.0, 3.0, 4.0)).thenReturn(expected);

        assertThat(service.route(1.0, 2.0, 3.0, 4.0)).isSameAs(expected);
        verify(routeProvider).route(1.0, 2.0, 3.0, 4.0);
    }

    @Test
    void routeSummaryAsksForNoGeometryAndCachesTheAnswer() {
        RouteResponse fetched = RouteResponse.builder().distanceKm(5.0).durationMinutes(9.0).geometry(List.of()).build();
        when(routeProvider.route(1.0, 2.0, 3.0, 4.0, false)).thenReturn(fetched);

        assertThat(service.routeSummary(1.0, 2.0, 3.0, 4.0)).isSameAs(fetched);
        verify(routeProvider).route(1.0, 2.0, 3.0, 4.0, false);
        verify(routeCache).put(1.0, 2.0, 3.0, 4.0, fetched);
    }

    @Test
    void routeSummaryServedFromTheCacheSkipsTheProvider() {
        RouteResponse cached = RouteResponse.builder().distanceKm(5.0).durationMinutes(9.0).geometry(List.of()).build();
        when(routeCache.find(1.0, 2.0, 3.0, 4.0)).thenReturn(Optional.of(cached));

        assertThat(service.routeSummary(1.0, 2.0, 3.0, 4.0)).isSameAs(cached);
        verifyNoInteractions(routeProvider);
    }

    @Test
    void routeSummaryValidatesBeforeTouchingCacheOrProvider() {
        assertThatThrownBy(() -> service.routeSummary(1.0, null, 3.0, 4.0)).hasMessageStartingWith("pickup");
        assertThatThrownBy(() -> service.routeSummary(1.0, 2.0, 91.0, 4.0)).hasMessageStartingWith("drop");
        verifyNoInteractions(routeProvider);
        verify(routeCache, org.mockito.Mockito.never()).find(org.mockito.ArgumentMatchers.anyDouble(),
                org.mockito.ArgumentMatchers.anyDouble(), org.mockito.ArgumentMatchers.anyDouble(),
                org.mockito.ArgumentMatchers.anyDouble());
    }

    @Test
    void routeValidatesPickupAndDropBeforeDelegating() {
        assertThatThrownBy(() -> service.route(null, 2.0, 3.0, 4.0)).hasMessageStartingWith("pickup");
        assertThatThrownBy(() -> service.route(1.0, 2.0, 3.0, 400.0)).hasMessageStartingWith("drop");
        verifyNoInteractions(routeProvider);
    }
}
