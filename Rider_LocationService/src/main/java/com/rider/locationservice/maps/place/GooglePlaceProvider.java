package com.rider.locationservice.maps.place;

import com.fasterxml.jackson.databind.JsonNode;
import com.rider.locationservice.maps.FallbackWarning;
import com.rider.locationservice.maps.GoogleMapsProperties;
import com.rider.locationservice.maps.MapsConstants;
import com.rider.locationservice.maps.MapsProperties;
import com.rider.locationservice.maps.dto.PlaceSuggestion;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Place provider backed by Google: Places API (New) text search for typing an address and the Geocoding API for a
 * point. Selected whenever {@code rider.maps.place-provider=google}.
 *
 * <p>Contract 9.1 (docs/RIDE_FLOW_FIXES_2026-11.md): any Google problem (key missing or refused, an API not enabled in
 * the Cloud project, quota, timeout, an error status in a 200 reply) <em>and</em> an empty Google answer are answered
 * from {@link PhotonPlaceProvider} instead, so search never comes back empty, and a point is never named by its raw
 * coordinates, only because Google is not ready. The fallback is logged at most once a minute.
 */
@Component(MapsConstants.PLACE_BEAN_GOOGLE)
@Slf4j
public class GooglePlaceProvider extends AbstractPlaceProvider {

    private final MapsProperties mapsProperties;
    private final GoogleMapsProperties properties;
    private final PlaceProvider photon;
    private final FallbackWarning searchFallback;
    private final FallbackWarning reverseFallback;

    public GooglePlaceProvider(MapsProperties mapsProperties, GoogleMapsProperties properties,
                               @Qualifier("mapsWebClient") WebClient webClient,
                               @Qualifier(MapsConstants.PLACE_BEAN_PHOTON) PlaceProvider photon,
                               Clock clock) {
        super(webClient);
        this.mapsProperties = mapsProperties;
        this.properties = properties;
        this.photon = photon;
        this.searchFallback = new FallbackWarning(log, clock, MapsConstants.FALLBACK_WARNING_INTERVAL);
        this.reverseFallback = new FallbackWarning(log, clock, MapsConstants.FALLBACK_WARNING_INTERVAL);
    }

    @Override
    public String key() {
        return MapsConstants.PROVIDER_GOOGLE;
    }

    @Override
    public List<PlaceSuggestion> search(String query, Double latitude, Double longitude) {
        try {
            List<PlaceSuggestion> results = googleSearch(query, latitude, longitude);
            if (!results.isEmpty()) {
                return results;
            }
            searchFallback.warn("Google place search", "no results");
        } catch (Exception e) {
            searchFallback.warn("Google place search", describe(e));
        }
        return photon.search(query, latitude, longitude);
    }

    @Override
    public PlaceSuggestion reverse(Double latitude, Double longitude) {
        try {
            PlaceSuggestion place = googleReverse(latitude, longitude);
            if (place != null) {
                return place;
            }
            reverseFallback.warn("Google reverse geocode", "no named result");
        } catch (Exception e) {
            reverseFallback.warn("Google reverse geocode", describe(e));
        }
        return photon.reverse(latitude, longitude);
    }

    private List<PlaceSuggestion> googleSearch(String query, Double latitude, Double longitude) {
        String apiKey = requireApiKey();
        String countryFilter = mapsProperties.getCountryFilter() == null ? "" : mapsProperties.getCountryFilter().trim();
        int pageSize = countryFilter.isEmpty() ? MapsConstants.SEARCH_FETCH_LIMIT : MapsConstants.SEARCH_FETCH_LIMIT_FILTERED;

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("textQuery", query.trim());
        body.put("pageSize", pageSize);
        if (latitude != null && longitude != null) {
            body.put("locationBias", Map.of("circle", Map.of(
                    "center", Map.of("latitude", latitude, "longitude", longitude),
                    "radius", properties.getSearchRadiusMeters())));
        }

        JsonNode root = post(
                properties.getPlacesBaseUrl() + MapsConstants.GOOGLE_PLACES_SEARCH_PATH,
                Map.of(MapsConstants.GOOGLE_API_KEY_HEADER, apiKey,
                        MapsConstants.GOOGLE_FIELD_MASK_HEADER, MapsConstants.GOOGLE_PLACES_FIELD_MASK),
                body);

        List<PlaceSuggestion> results = new ArrayList<>();
        for (JsonNode place : root.path("places")) {
            JsonNode location = place.path("location");
            if (!location.has("latitude") || !location.has("longitude")) {
                continue;
            }
            JsonNode components = place.path("addressComponents");
            String name = PlaceText.text(place.path("displayName"), "text");
            String city = component(components, "longText", MapsConstants.ADDRESS_TYPE_CITY,
                    MapsConstants.ADDRESS_TYPE_POSTAL_TOWN, MapsConstants.ADDRESS_TYPE_DISTRICT);
            String state = component(components, "longText", MapsConstants.ADDRESS_TYPE_STATE);
            String country = component(components, "longText", MapsConstants.ADDRESS_TYPE_COUNTRY);

            if (!countryFilter.isEmpty() && (country == null || !country.equalsIgnoreCase(countryFilter))) {
                continue;
            }

            String formatted = PlaceText.text(place, "formattedAddress");
            if (name == null) {
                name = PlaceText.firstMeaningfulSegment(formatted);
            }
            if (name == null) {
                continue;
            }
            results.add(PlaceSuggestion.builder()
                    .name(name)
                    .label(formatted != null ? formatted : PlaceText.label(name, city, state, country))
                    .city(city)
                    .state(state)
                    .country(country)
                    .latitude(location.path("latitude").asDouble())
                    .longitude(location.path("longitude").asDouble())
                    .build());
        }
        return results;
    }

    /** The named place at the point, or null when Google has nothing better than a plus code or a bare number. */
    private PlaceSuggestion googleReverse(Double latitude, Double longitude) {
        String apiKey = requireApiKey();
        // The Geocoding API takes its key as a query parameter, so this URL must never be logged.
        JsonNode root = get(UriComponentsBuilder
                .fromHttpUrl(properties.getGeocodingBaseUrl())
                .path(MapsConstants.GOOGLE_GEOCODE_PATH)
                .queryParam("latlng", latitude + "," + longitude)
                .queryParam("key", apiKey)
                .encode().build().toUri());
        String status = root.path("status").asText("");
        if (MapsConstants.GOOGLE_GEOCODE_STATUS_ZERO_RESULTS.equals(status)) {
            return null;
        }
        if (!MapsConstants.GOOGLE_GEOCODE_STATUS_OK.equals(status)) {
            throw new IllegalStateException("Google Geocoding status " + status);
        }

        for (JsonNode result : root.path("results")) {
            if (hasType(result, MapsConstants.GOOGLE_TYPE_PLUS_CODE)) {
                continue;
            }
            JsonNode components = result.path("address_components");
            String formatted = PlaceText.text(result, "formatted_address");
            String name = PlaceText.firstMeaningfulSegment(formatted);
            if (name == null) {
                name = component(components, "long_name", MapsConstants.GOOGLE_NAME_COMPONENT_TYPES);
            }
            if (name == null) {
                continue;
            }
            return PlaceSuggestion.builder()
                    .name(name)
                    .label(formatted == null ? name : formatted)
                    .city(component(components, "long_name", MapsConstants.ADDRESS_TYPE_CITY,
                            MapsConstants.ADDRESS_TYPE_POSTAL_TOWN, MapsConstants.ADDRESS_TYPE_DISTRICT))
                    .state(component(components, "long_name", MapsConstants.ADDRESS_TYPE_STATE))
                    .country(component(components, "long_name", MapsConstants.ADDRESS_TYPE_COUNTRY))
                    .latitude(latitude)
                    .longitude(longitude)
                    .build();
        }
        return null;
    }

    private static boolean hasType(JsonNode result, String type) {
        for (JsonNode candidate : result.path("types")) {
            if (type.equals(candidate.asText())) {
                return true;
            }
        }
        return false;
    }

    /** The name of the first address component that has one of the types, trying the types in the order given. */
    private static String component(JsonNode components, String nameField, String... types) {
        for (String type : types) {
            for (JsonNode component : components) {
                for (JsonNode candidate : component.path("types")) {
                    if (type.equals(candidate.asText())) {
                        String value = PlaceText.text(component, nameField);
                        if (value != null) {
                            return value;
                        }
                    }
                }
            }
        }
        return null;
    }

    private String requireApiKey() {
        String key = properties.getApiKey();
        if (key == null || key.isBlank()) {
            throw new IllegalStateException("rider.maps.google.api-key is empty");
        }
        return key;
    }

    /** What went wrong, without the request URL (the Geocoding call carries the key in it). */
    private static String describe(Exception e) {
        if (e instanceof WebClientResponseException http) {
            return "HTTP " + http.getStatusCode().value();
        }
        return e.getClass().getSimpleName() + (e instanceof IllegalStateException ? ": " + e.getMessage() : "");
    }
}
