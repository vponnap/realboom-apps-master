package com.railcab.franchise.adapter.out.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.railcab.configclient.city.CityLocator;
import com.railcab.configclient.city.CityLookup;
import com.railcab.configclient.city.ServiceArea;

/** The place at a point: the linked place of the city found there; nothing outside every city, for an unlinked city or an outage. */
class CityPlaceLocatorTest {
    private final CityLocator cities = mock(CityLocator.class);
    private final CityPlaceLocator locator = new CityPlaceLocator(cities);

    private static ServiceArea city(String locationId) {
        return new ServiceArea("VJA", "Vijayawada", "T1", "Asia/Kolkata", "LIVE", null, null, List.of(), "org-a", locationId);
    }

    @Test
    void theCityFoundGivesItsLinkedPlace() {
        when(cities.locate(16.5, 80.6, "org-a")).thenReturn(CityLookup.found(city(" loc-1 ")));

        assertThat(locator.placeAt(16.5, 80.6, "org-a")).contains("loc-1");
    }

    @Test
    void noPlaceOutsideEveryCityForAnUnlinkedCityOrWhenConfigCannotBeRead() {
        when(cities.locate(1, 1, "org-a")).thenReturn(CityLookup.outside());
        when(cities.locate(2, 2, "org-a")).thenReturn(CityLookup.found(city(" ")));
        when(cities.locate(3, 3, "org-a")).thenReturn(CityLookup.unknown());

        assertThat(locator.placeAt(1, 1, "org-a")).isEmpty();
        assertThat(locator.placeAt(2, 2, "org-a")).isEmpty();
        assertThat(locator.placeAt(3, 3, "org-a")).isEmpty();
    }
}
