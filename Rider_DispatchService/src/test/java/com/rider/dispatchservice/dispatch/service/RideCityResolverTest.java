package com.rider.dispatchservice.dispatch.service;

import com.railcab.configclient.city.CityLocator;
import com.railcab.configclient.city.CityLookup;
import com.railcab.configclient.city.GeoPoint;
import com.railcab.configclient.city.ServiceArea;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RideCityResolverTest {

    private final CityLocator locator = mock(CityLocator.class);
    private final RideCityResolver resolver = new RideCityResolver(locator);

    private static ServiceArea area(String code) {
        return new ServiceArea(code, code, null, null, "LIVE", new GeoPoint(17.4, 78.5), 30.0, List.of(), "org-a");
    }

    @Test
    void aCarriedCityCodeIsUsedTrimmedAndUpperCaseWithoutALookup() {
        assertThat(resolver.resolve(" hyd ", 17.4, 78.5, "org-a")).isEqualTo("HYD");
        verify(locator, never()).locate(anyDouble(), anyDouble(), any());
    }

    @Test
    void noCarriedCity_isLookedUpFromThePickupForTheOrganization() {
        when(locator.locate(17.4, 78.5, "org-a")).thenReturn(CityLookup.found(area("hyd")));

        assertThat(resolver.resolve(null, 17.4, 78.5, "org-a")).isEqualTo("HYD");
        assertThat(resolver.resolve("  ", 17.4, 78.5, "org-a")).isEqualTo("HYD");
    }

    @Test
    void outsideEveryCityOrConfigUnknown_meansNoCity() {
        when(locator.locate(1.0, 2.0, "org-a")).thenReturn(CityLookup.outside());
        when(locator.locate(3.0, 4.0, "org-a")).thenReturn(CityLookup.unknown());

        assertThat(resolver.resolve(null, 1.0, 2.0, "org-a")).isNull();
        assertThat(resolver.resolve(null, 3.0, 4.0, "org-a")).isNull();
        assertThat(resolver.resolve(null, 5.0, 6.0, "org-a")).isNull(); // locator answered nothing
    }

    @Test
    void noPickupOrNoLocator_meansNoCity() {
        assertThat(resolver.resolve(null, null, 78.5, "org-a")).isNull();
        assertThat(resolver.resolve(null, 17.4, null, "org-a")).isNull();
        verify(locator, never()).locate(anyDouble(), anyDouble(), any());

        @SuppressWarnings("unchecked")
        ObjectProvider<CityLocator> none = mock(ObjectProvider.class);
        assertThat(new RideCityResolver(none).resolve(null, 17.4, 78.5, "org-a")).isNull();
        assertThat(new RideCityResolver(none).resolve("blr", 17.4, 78.5, "org-a")).isEqualTo("BLR");
    }

    @Test
    void aCarriedCodeTooLongForTheColumn_isIgnoredAndTheCityLookedUp() {
        when(locator.locate(17.4, 78.5, "org-a")).thenReturn(CityLookup.found(area("HYD")));

        assertThat(resolver.resolve("X".repeat(DispatchConstants.CITY_CODE_MAX_LENGTH + 1), 17.4, 78.5, "org-a"))
                .isEqualTo("HYD");
        assertThat(RideCityResolver.normalize("X".repeat(DispatchConstants.CITY_CODE_MAX_LENGTH))).hasSize(20);
    }
}
