package com.railcab.franchise.adapter.out.config;

import java.util.Optional;

import org.springframework.stereotype.Component;

import com.railcab.configclient.city.CityLocator;
import com.railcab.configclient.city.CityLookup;
import com.railcab.franchise.domain.demand.PlaceLocator;

/**
 * {@link PlaceLocator} through Rider_ConfigService's operating cities: the city containing the point (the organization's own
 * before a shared one, as {@link CityLocator} decides) and the franchise place it is linked to. The city list is cached per
 * organization by the locator, so a lookup makes no remote call; when Config cannot be read and nothing is cached, no place is
 * found (the app then shows no prompt).
 */
@Component
class CityPlaceLocator implements PlaceLocator {

    private final CityLocator cities;

    CityPlaceLocator(CityLocator cities) {
        this.cities = cities;
    }

    @Override
    public Optional<String> placeAt(double lat, double lng, String tenantId) {
        CityLookup found = cities.locate(lat, lng, tenantId);
        if (!found.isFound()) {
            return Optional.empty();
        }
        String place = found.area().locationId();
        return place == null || place.isBlank() ? Optional.empty() : Optional.of(place.trim());
    }
}
