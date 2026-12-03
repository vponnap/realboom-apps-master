package com.rider.locationservice.location.service;

import com.railcab.configclient.city.CityLocator;
import com.railcab.configclient.city.CityLookup;
import com.railcab.configclient.city.GeoPoint;
import com.railcab.configclient.city.ServiceArea;
import com.rider.locationservice.config.LocationSettings;
import com.rider.locationservice.geo.GeoIndexProperties;
import com.rider.locationservice.geo.LocationFilterProperties;
import com.rider.locationservice.location.heartbeat.HeartbeatProperties;
import com.rider.locationservice.security.AuthPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NearbyDisplayRadiusServiceTest {

    private static final ServiceArea HYD_A = new ServiceArea("HYD", "Hyderabad", "METRO", "Asia/Kolkata", "LIVE",
            new GeoPoint(17.4, 78.5), 20.0, List.of(), "org-a");

    private CityLocator locator;
    private LocationSettings settings;
    private NearbyDisplayRadiusService service;

    @BeforeEach
    void setUp() {
        locator = mock(CityLocator.class);
        settings = mock(LocationSettings.class);
        service = new NearbyDisplayRadiusService(locator, settings);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static void signedInAs(String tenantId) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthPrincipal("c1", "CUSTOMER", tenantId), null, List.of()));
    }

    @Test
    void aGivenRadius_isUsedAsBefore_withoutAnyLookup() {
        assertThat(service.radiusKm(17.4, 78.5, 7.5)).isEqualTo(7.5);

        verify(locator, never()).locate(anyDouble(), anyDouble(), any());
    }

    @Test
    void noRadius_usesTheDisplayRadiusOfTheCityAtThePoint() {
        signedInAs("org-a");
        when(locator.locate(17.4, 78.5, "org-a")).thenReturn(CityLookup.found(HYD_A));
        when(settings.nearbyDisplayRadiusKm("HYD", "org-a")).thenReturn(1.5);

        assertThat(service.radiusKm(17.4, 78.5, null)).isEqualTo(1.5);
    }

    @Test
    void organizationA_cityIsNeverUsedForOrganizationB() {
        when(locator.locate(17.4, 78.5, "org-a")).thenReturn(CityLookup.found(HYD_A));
        when(locator.locate(17.4, 78.5, "org-b")).thenReturn(CityLookup.outside());
        when(settings.nearbyDisplayRadiusKm("HYD", "org-a")).thenReturn(1.5);
        when(settings.nearbyDisplayRadiusKm(null, "org-b")).thenReturn(3.0);

        signedInAs("org-b");
        assertThat(service.radiusKm(17.4, 78.5, null)).isEqualTo(3.0);
        verify(settings, never()).nearbyDisplayRadiusKm("HYD", "org-b");
    }

    @Test
    void unknownCity_readsTheOrganizationValue() {
        signedInAs("org-a");
        when(locator.locate(anyDouble(), anyDouble(), any())).thenReturn(CityLookup.unknown());
        when(settings.nearbyDisplayRadiusKm(null, "org-a")).thenReturn(3.0);

        assertThat(service.radiusKm(17.4, 78.5, null)).isEqualTo(3.0);
    }

    @Test
    void withoutLiveConfig_theSearchKeepsItsOwnDefault() {
        @SuppressWarnings("unchecked")
        ObjectProvider<CityLocator> none = mock(ObjectProvider.class);
        NearbyDisplayRadiusService off = new NearbyDisplayRadiusService(none, new LocationSettings(
                new HeartbeatProperties(), new GeoIndexProperties(), new LocationFilterProperties()));

        assertThat(off.radiusKm(17.4, 78.5, null)).isNull();
        assertThat(off.radiusKm(17.4, 78.5, 4.0)).isEqualTo(4.0);
    }
}
