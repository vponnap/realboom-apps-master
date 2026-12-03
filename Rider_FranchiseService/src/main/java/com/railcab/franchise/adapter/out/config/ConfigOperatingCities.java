package com.railcab.franchise.adapter.out.config;

import java.util.List;

import org.springframework.stereotype.Component;

import com.railcab.configclient.city.CityLocator;
import com.railcab.franchise.domain.setup.OperatingCities;

/**
 * {@link OperatingCities} through Rider_ConfigService's city list, read by the shared {@link CityLocator} (cached per organization,
 * never throws: an outage with nothing cached answers an empty list).
 */
@Component
class ConfigOperatingCities implements OperatingCities {

    private final CityLocator cities;

    ConfigOperatingCities(CityLocator cities) {
        this.cities = cities;
    }

    @Override
    public List<CityLink> cities(String tenantId) {
        return cities.areas(tenantId).stream()
                .map(area -> new CityLink(area.code(), area.name(), area.locationId() == null || area.locationId().isBlank() ? null : area.locationId().trim()))
                .toList();
    }
}
