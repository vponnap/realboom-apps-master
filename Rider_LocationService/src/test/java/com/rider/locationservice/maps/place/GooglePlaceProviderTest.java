package com.rider.locationservice.maps.place;

import com.rider.locationservice.maps.GoogleMapsProperties;
import com.rider.locationservice.maps.MapsProperties;
import com.rider.locationservice.maps.dto.PlaceSuggestion;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;

import java.io.IOException;
import java.time.Clock;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The Google place provider against a local mock server: request shape, parsing, and the Photon fallback. */
class GooglePlaceProviderTest {

    private static final String PLACES = """
            {"places":[
              {"displayName":{"text":"Charminar","languageCode":"en"},
               "formattedAddress":"Char Kaman, Ghansi Bazaar, Hyderabad, Telangana 500002, India",
               "location":{"latitude":17.3616,"longitude":78.4747},
               "addressComponents":[
                 {"longText":"Hyderabad","types":["locality","political"]},
                 {"longText":"Telangana","types":["administrative_area_level_1","political"]},
                 {"longText":"India","types":["country","political"]}]},
              {"displayName":{"text":"Louvre"},
               "formattedAddress":"Rue de Rivoli, Paris, France",
               "location":{"latitude":48.86,"longitude":2.33},
               "addressComponents":[
                 {"longText":"Paris","types":["locality"]},
                 {"longText":"France","types":["country"]}]},
              {"displayName":{"text":"No location"},"formattedAddress":"Nowhere"}
            ]}""";

    private static final String PHOTON = """
            {"features":[{"geometry":{"coordinates":[78.4,17.3]},"properties":{"name":"Photon place","city":"Hyderabad","country":"India"}}]}""";

    private static final String GEOCODE = """
            {"status":"OK","results":[{
              "formatted_address":"12 MG Road, Bengaluru, Karnataka 560001, India",
              "address_components":[
                {"long_name":"12","types":["street_number"]},
                {"long_name":"Bengaluru","types":["locality","political"]},
                {"long_name":"Karnataka","types":["administrative_area_level_1","political"]},
                {"long_name":"India","types":["country","political"]}]}]}""";

    private MockWebServer server;
    private MapsProperties maps;
    private GoogleMapsProperties google;
    private GooglePlaceProvider provider;

    @BeforeEach
    void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        String base = server.url("/").toString().replaceAll("/$", "");
        maps = new MapsProperties();
        maps.setPhotonBaseUrl(base);
        maps.setCountryFilter("");
        google = new GoogleMapsProperties();
        google.setPlacesBaseUrl(base);
        google.setGeocodingBaseUrl(base);
        google.setApiKey("k");
        WebClient client = WebClient.create();
        provider = new GooglePlaceProvider(maps, google, client, new PhotonPlaceProvider(maps, client), Clock.systemUTC());
    }

    @AfterEach
    void tearDown() throws IOException {
        server.shutdown();
    }

    private void json(String body) {
        server.enqueue(new MockResponse().setHeader("Content-Type", "application/json").setBody(body));
    }

    @Test
    void searchSendsAPostWithTheKeyFieldMaskQueryAndLocationBias() throws Exception {
        json(PLACES);

        provider.search(" char ", 17.0, 78.0);

        RecordedRequest request = server.takeRequest();
        assertThat(request.getMethod()).isEqualTo("POST");
        assertThat(request.getPath()).isEqualTo("/v1/places:searchText");
        assertThat(request.getHeader("X-Goog-Api-Key")).isEqualTo("k");
        assertThat(request.getHeader("X-Goog-FieldMask"))
                .isEqualTo("places.displayName,places.formattedAddress,places.location,places.addressComponents");
        String body = request.getBody().readUtf8();
        assertThat(body).contains("\"textQuery\":\"char\"").contains("\"pageSize\":8")
                .contains("\"latitude\":17.0").contains("\"longitude\":78.0").contains("\"radius\":50000.0");
    }

    @Test
    void searchWithoutAPointSendsNoLocationBias() throws Exception {
        json(PLACES);

        provider.search("char", null, null);

        assertThat(server.takeRequest().getBody().readUtf8()).doesNotContain("locationBias");
    }

    @Test
    void searchMapsPlacesAndSkipsOnesWithoutALocation() {
        json(PLACES);

        List<PlaceSuggestion> out = provider.search("char", null, null);

        assertThat(out).hasSize(2);
        PlaceSuggestion first = out.get(0);
        assertThat(first.getName()).isEqualTo("Charminar");
        assertThat(first.getLabel()).isEqualTo("Char Kaman, Ghansi Bazaar, Hyderabad, Telangana 500002, India");
        assertThat(first.getCity()).isEqualTo("Hyderabad");
        assertThat(first.getState()).isEqualTo("Telangana");
        assertThat(first.getCountry()).isEqualTo("India");
        assertThat(first.getLatitude()).isEqualTo(17.3616);
        assertThat(first.getLongitude()).isEqualTo(78.4747);
    }

    @Test
    void searchAppliesTheCountryFilterAndAsksForMore() throws Exception {
        maps.setCountryFilter(" india ");
        json(PLACES);

        List<PlaceSuggestion> out = provider.search("char", null, null);

        assertThat(out).extracting(PlaceSuggestion::getName).containsExactly("Charminar");
        assertThat(server.takeRequest().getBody().readUtf8()).contains("\"pageSize\":20");
    }

    @Test
    void searchBuildsTheLabelWhenGoogleSendsNoFormattedAddress() {
        json("{\"places\":[{\"displayName\":{\"text\":\"Cafe\"},\"location\":{\"latitude\":1.0,\"longitude\":2.0},"
                + "\"addressComponents\":[{\"longText\":\"Pune\",\"types\":[\"postal_town\"]},{\"longText\":\"India\",\"types\":[\"country\"]}]}]}");

        PlaceSuggestion p = provider.search("cafe", null, null).get(0);

        assertThat(p.getLabel()).isEqualTo("Cafe, Pune, India");
        assertThat(p.getCity()).isEqualTo("Pune");
    }

    @Test
    void anEmptyGoogleAnswerIsAnsweredByPhoton() throws Exception {
        json("{}");
        json(PHOTON);

        List<PlaceSuggestion> out = provider.search("hitech city", null, null);

        assertThat(out).extracting(PlaceSuggestion::getName).containsExactly("Photon place");
        assertThat(server.getRequestCount()).isEqualTo(2);
        server.takeRequest();
        // Encoded exactly once: a double-encoded "%2520" made every multi-word search come back empty.
        assertThat(server.takeRequest().getPath()).contains("q=hitech%20city").doesNotContain("%25").contains("lang=en");
    }

    @Test
    void searchNamesAGooglePlaceWithoutADisplayNameFromItsAddress() {
        json("{\"places\":[{\"formattedAddress\":\"8-2-293, Road No. 36, Jubilee Hills, Hyderabad\","
                + "\"location\":{\"latitude\":1.0,\"longitude\":2.0}}]}");

        assertThat(provider.search("road 36", null, null).get(0).getName()).isEqualTo("Road No. 36");
    }

    @Test
    void searchFallsBackToPhotonWhenGoogleRefusesTheKey() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(403).setBody("{\"error\":{\"status\":\"PERMISSION_DENIED\"}}"));
        json(PHOTON);

        List<PlaceSuggestion> out = provider.search("char", 17.0, 78.0);

        assertThat(out).extracting(PlaceSuggestion::getName).containsExactly("Photon place");
        assertThat(server.takeRequest().getPath()).isEqualTo("/v1/places:searchText");
        assertThat(server.takeRequest().getPath()).startsWith("/api").contains("q=char");
    }

    @Test
    void searchWithoutAKeyGoesStraightToPhotonWithoutCallingGoogle() throws Exception {
        google.setApiKey("  ");
        json(PHOTON);

        List<PlaceSuggestion> out = provider.search("char", null, null);

        assertThat(out).extracting(PlaceSuggestion::getName).containsExactly("Photon place");
        assertThat(server.getRequestCount()).isEqualTo(1);
        assertThat(server.takeRequest().getPath()).startsWith("/api");
    }

    @Test
    void reverseReadsTheFirstResultAndSendsTheKeyAndPoint() throws Exception {
        json(GEOCODE);

        PlaceSuggestion p = provider.reverse(12.97, 77.59);

        assertThat(p.getName()).isEqualTo("12 MG Road");
        assertThat(p.getLabel()).isEqualTo("12 MG Road, Bengaluru, Karnataka 560001, India");
        assertThat(p.getCity()).isEqualTo("Bengaluru");
        assertThat(p.getState()).isEqualTo("Karnataka");
        assertThat(p.getCountry()).isEqualTo("India");
        assertThat(p.getLatitude()).isEqualTo(12.97);
        assertThat(p.getLongitude()).isEqualTo(77.59);
        RecordedRequest request = server.takeRequest();
        assertThat(request.getMethod()).isEqualTo("GET");
        assertThat(request.getPath()).startsWith("/maps/api/geocode/json").contains("latlng=12.97,77.59").contains("key=k");
    }

    @Test
    void reverseWithNoGoogleResultsAsksPhoton() {
        json("{\"status\":\"ZERO_RESULTS\",\"results\":[]}");
        json("{\"features\":[{\"properties\":{\"street\":\"Road No. 36\",\"housenumber\":\"12\",\"city\":\"Hyderabad\"}}]}");

        PlaceSuggestion p = provider.reverse(1.5, 2.5);

        assertThat(p.getName()).isEqualTo("12 Road No. 36");
        assertThat(p.getLabel()).isEqualTo("12 Road No. 36, Hyderabad");
        assertThat(server.getRequestCount()).isEqualTo(2);
    }

    @Test
    void reverseSkipsPlusCodesAndHouseNumbersForTheName() {
        json("{\"status\":\"OK\",\"results\":["
                + "{\"types\":[\"plus_code\"],\"formatted_address\":\"7JCM+XX Hyderabad\"},"
                + "{\"types\":[\"street_address\"],\"formatted_address\":\"8-2-293/82/A, Road No. 36, Jubilee Hills, Hyderabad\","
                + "\"address_components\":[{\"long_name\":\"Hyderabad\",\"types\":[\"locality\"]}]}]}");

        PlaceSuggestion p = provider.reverse(17.43, 78.41);

        assertThat(p.getName()).isEqualTo("Road No. 36");
        assertThat(p.getLabel()).startsWith("8-2-293/82/A");
        assertThat(p.getCity()).isEqualTo("Hyderabad");
        assertThat(server.getRequestCount()).isEqualTo(1);
    }

    @Test
    void reverseFallsBackToPhotonWhenGoogleAnswersWithAnErrorStatus() {
        // The Geocoding API answers 200 with REQUEST_DENIED when it is not enabled for the key's project.
        json("{\"status\":\"REQUEST_DENIED\",\"error_message\":\"API not enabled\",\"results\":[]}");
        json("{\"features\":[{\"properties\":{\"name\":\"Photon road\",\"country\":\"India\"}}]}");

        PlaceSuggestion p = provider.reverse(17.3, 78.4);

        assertThat(p.getName()).isEqualTo("Photon road");
        assertThat(server.getRequestCount()).isEqualTo(2);
    }

    @Test
    void reverseFallsBackToPhotonOnATransportError() {
        server.enqueue(new MockResponse().setResponseCode(503));
        json("{\"features\":[]}");

        PlaceSuggestion p = provider.reverse(1.5, 2.5);

        assertThat(p.getLabel()).isEqualTo("Near 1.5000, 2.5000");
        assertThat(server.getRequestCount()).isEqualTo(2);
    }

    @Test
    void reverseWithoutAKeyGoesStraightToPhoton() {
        google.setApiKey("");
        json("{\"features\":[{\"properties\":{\"name\":\"Photon road\"}}]}");

        assertThat(provider.reverse(17.3, 78.4).getName()).isEqualTo("Photon road");
        assertThat(server.getRequestCount()).isEqualTo(1);
    }

    @Test
    void reverseWithNothingNamedAnywhereIsAShortNearLabel() {
        json("{\"status\":\"OK\",\"results\":[{\"address_components\":[{\"long_name\":\"India\",\"types\":[\"country\"]}]}]}");
        json("{\"features\":[]}");

        PlaceSuggestion p = provider.reverse(17.3, 78.4);

        assertThat(p.getName()).isEqualTo("Near 17.3000, 78.4000");
        assertThat(p.getLabel()).isEqualTo(p.getName());
        assertThat(server.getRequestCount()).isEqualTo(2);
    }
}
