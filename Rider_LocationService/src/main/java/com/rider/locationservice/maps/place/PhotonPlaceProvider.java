package com.rider.locationservice.maps.place;

import com.fasterxml.jackson.databind.JsonNode;
import com.rider.locationservice.maps.MapsConstants;
import com.rider.locationservice.maps.MapsProperties;
import com.rider.locationservice.maps.dto.PlaceSuggestion;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.ArrayList;
import java.util.List;

/**
 * Default place provider: Photon (OpenStreetMap data), free and keyless. Selected whenever
 * {@code rider.maps.place-provider} is "photon" (the default). It is also what the Google provider falls back to.
 *
 * <p>Many OpenStreetMap features (houses, streets, residential areas) have no {@code name}; they are named from their
 * street, locality or district instead (see {@link PlaceText#photonName}), so a reverse lookup answers "Road No. 36"
 * rather than the raw coordinates.
 */
@Component(MapsConstants.PLACE_BEAN_PHOTON)
@Slf4j
public class PhotonPlaceProvider extends AbstractPlaceProvider {

    private final MapsProperties properties;

    public PhotonPlaceProvider(MapsProperties properties, @Qualifier("mapsWebClient") WebClient webClient) {
        super(webClient);
        this.properties = properties;
    }

    @Override
    public String key() {
        return MapsConstants.PROVIDER_PHOTON;
    }

    @Override
    public List<PlaceSuggestion> search(String query, Double latitude, Double longitude) {
        try {
            String activeCountryFilter = properties.getCountryFilter() == null ? "" : properties.getCountryFilter().trim();
            // Fetch more results from Photon when filtering by country so we have enough after the filter is applied
            int fetchLimit = activeCountryFilter.isEmpty() ? MapsConstants.SEARCH_FETCH_LIMIT : MapsConstants.SEARCH_FETCH_LIMIT_FILTERED;

            UriComponentsBuilder builder = UriComponentsBuilder
                    .fromHttpUrl(properties.getPhotonBaseUrl())
                    .path(MapsConstants.PHOTON_SEARCH_PATH)
                    .queryParam("q", query.trim())
                    .queryParam("limit", fetchLimit)
                    .queryParam(MapsConstants.PHOTON_PARAM_LANG, MapsConstants.PHOTON_LANG);

            if (latitude != null && longitude != null) {
                builder.queryParam("lat", latitude).queryParam("lon", longitude);
            }

            JsonNode root = get(builder.encode().build().toUri());
            List<PlaceSuggestion> results = new ArrayList<>();
            for (JsonNode feature : root.path("features")) {
                JsonNode props = feature.path("properties");
                JsonNode coords = feature.path("geometry").path("coordinates");
                if (!coords.isArray() || coords.size() < 2) {
                    continue;
                }

                String name = PlaceText.photonName(props);
                if (name == null) {
                    continue;
                }
                String city = PlaceText.firstText(props, "city", "town", "village", "county");
                String state = PlaceText.text(props, "state");
                String country = PlaceText.text(props, "country");

                if (!activeCountryFilter.isEmpty() &&
                        (country == null || !country.equalsIgnoreCase(activeCountryFilter))) {
                    continue;
                }

                results.add(PlaceSuggestion.builder()
                        .name(name)
                        .label(PlaceText.label(name, PlaceText.firstText(props, "locality", "district"), city, state, country))
                        .city(city)
                        .state(state)
                        .country(country)
                        .latitude(coords.get(1).asDouble())
                        .longitude(coords.get(0).asDouble())
                        .build());
            }
            return results;
        } catch (Exception e) {
            log.warn("Maps search unavailable: {}", e.getMessage());
            return List.of();
        }
    }

    @Override
    public PlaceSuggestion reverse(Double latitude, Double longitude) {
        try {
            JsonNode root = get(UriComponentsBuilder
                    .fromHttpUrl(properties.getPhotonBaseUrl())
                    .path(MapsConstants.PHOTON_REVERSE_PATH)
                    .queryParam("lat", latitude)
                    .queryParam("lon", longitude)
                    .queryParam(MapsConstants.PHOTON_PARAM_LANG, MapsConstants.PHOTON_LANG)
                    .encode().build().toUri());
            JsonNode feature = root.path("features").isArray() && root.path("features").size() > 0
                    ? root.path("features").get(0)
                    : null;
            if (feature == null) {
                log.debug("Photon returned no reverse-geocode feature for lat={}, lon={}", latitude, longitude);
                return PlaceText.coordinatesOnly(latitude, longitude);
            }

            JsonNode props = feature.path("properties");
            String name = PlaceText.photonName(props);
            String city = PlaceText.firstText(props, "city", "town", "village", "county");
            String state = PlaceText.text(props, "state");
            String country = PlaceText.text(props, "country");
            String displayName = name == null ? PlaceText.coordinateLabel(latitude, longitude) : name;

            return PlaceSuggestion.builder()
                    .name(displayName)
                    .label(PlaceText.label(displayName, PlaceText.firstText(props, "locality", "district"), city, state, country))
                    .city(city)
                    .state(state)
                    .country(country)
                    .latitude(latitude)
                    .longitude(longitude)
                    .build();
        } catch (Exception e) {
            log.warn("Reverse geocode unavailable: {}", e.getMessage());
            return PlaceText.coordinatesOnly(latitude, longitude);
        }
    }
}
