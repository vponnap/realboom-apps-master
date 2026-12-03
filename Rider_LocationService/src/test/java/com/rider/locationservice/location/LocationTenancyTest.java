package com.rider.locationservice.location;

import com.rider.locationservice.config.LocationSettings;
import com.rider.locationservice.geo.FilteredLocation;
import com.rider.locationservice.geo.GeoIndex;
import com.rider.locationservice.geo.LocationFilterService;
import com.rider.locationservice.location.dto.LocationPingRequest;
import com.rider.locationservice.location.heartbeat.DriverHeartbeatRepository;
import com.rider.locationservice.location.live.ActiveDriverRepository;
import com.rider.locationservice.location.live.LiveDriversPage;
import com.rider.locationservice.location.live.LiveFleetService;
import com.rider.locationservice.location.repository.DriverLocationRepository;
import com.rider.locationservice.location.repository.DriverPingWrite;
import com.rider.locationservice.location.repository.DriverPingWriter;
import com.rider.locationservice.location.repository.StoredLocation;
import com.rider.locationservice.location.service.DriverLocationService;
import com.rider.locationservice.security.AuthPrincipal;
import com.rider.locationservice.security.TenantAccess;
import com.rider.locationservice.shared.exception.NotFoundException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Driver locations are separated per organization: stamped on ping, hidden from other organizations on every read. */
class LocationTenancyTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

    private GeoIndex geoIndex;
    private LocationFilterService filter;
    private DriverLocationRepository locations;
    private DriverPingWriter writer;
    private ActiveDriverRepository active;
    private DriverLocationService service;
    private LiveFleetService fleet;

    @BeforeEach
    void setUp() {
        geoIndex = mock(GeoIndex.class);
        filter = mock(LocationFilterService.class);
        locations = mock(DriverLocationRepository.class);
        writer = mock(DriverPingWriter.class);
        active = mock(ActiveDriverRepository.class);
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        service = new DriverLocationService(geoIndex, filter, mock(LocationSettings.class), locations,
                writer, mock(StringRedisTemplate.class), mock(DriverHeartbeatRepository.class), clock);
        fleet = new LiveFleetService(active, locations, clock);
    }

    @AfterEach
    void clearCaller() {
        SecurityContextHolder.clearContext();
    }

    private static void callerIs(String role, String tenantId) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(new AuthPrincipal("u1", role, tenantId), null, List.of()));
    }

    private static StoredLocation at(String tenantId) {
        return new StoredLocation(12.9, 77.6, 5L, tenantId);
    }

    private static LocationPingRequest ping() {
        LocationPingRequest request = new LocationPingRequest();
        request.setLatitude(12.9);
        request.setLongitude(77.6);
        request.setTimestamp(5L);
        return request;
    }

    @Test
    void ping_stampsTheCallersOrganization() {
        when(filter.filter(eq("d1"), anyDouble(), anyDouble(), org.mockito.ArgumentMatchers.any(), anyLong()))
                .thenReturn(new FilteredLocation(12.9, 77.6));
        callerIs("DRIVER", "org-a");

        service.ping("d1", ping());

        verify(writer).write(new DriverPingWrite("d1", 12.9, 77.6, 5L, "org-a", false, NOW.toEpochMilli()));
    }

    @Test
    void ping_serviceOrUserWithoutOrganizationStoresNull() {
        when(filter.filter(eq("d1"), anyDouble(), anyDouble(), org.mockito.ArgumentMatchers.any(), anyLong()))
                .thenReturn(new FilteredLocation(12.9, 77.6));
        callerIs("SERVICE", null);
        service.ping("d1", ping());
        callerIs("DRIVER", null);
        service.ping("d1", ping());

        verify(writer, org.mockito.Mockito.times(2))
                .write(new DriverPingWrite("d1", 12.9, 77.6, 5L, null, false, NOW.toEpochMilli()));
    }

    @Test
    void currentLocation_ownAndLegacyVisible_otherOrganizationLooksMissing() {
        when(locations.findByDriverId("own")).thenReturn(Optional.of(at("org-a")));
        when(locations.findByDriverId("legacy")).thenReturn(Optional.of(at(null)));
        when(locations.findByDriverId("other")).thenReturn(Optional.of(at("org-b")));
        callerIs("CUSTOMER", "org-a");

        assertThat(service.getCurrentLocation("own").getDriverId()).isEqualTo("own");
        assertThat(service.getCurrentLocation("legacy").getDriverId()).isEqualTo("legacy");
        assertThatThrownBy(() -> service.getCurrentLocation("other")).isInstanceOf(NotFoundException.class);
    }

    /** The internal driver-position read for Rider_RideService: a service caller acting for org-a never sees org-b's driver. */
    @Test
    void currentLocation_serviceCallerForAnOrganizationSeesOnlyThatOrganizationsDrivers() {
        when(locations.findByDriverId("own")).thenReturn(Optional.of(at("org-a")));
        when(locations.findByDriverId("other")).thenReturn(Optional.of(at("org-b")));
        callerIs("SERVICE", "org-a");

        assertThat(com.rider.locationservice.location.dto.DriverPositionResponse
                .from(service.getCurrentLocation("own")).lat()).isEqualTo(12.9);
        assertThatThrownBy(() -> service.getCurrentLocation("other")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void currentLocation_userWithoutOrganizationSeesOnlyLegacy_serviceSeesAll() {
        when(locations.findByDriverId("own")).thenReturn(Optional.of(at("org-a")));
        when(locations.findByDriverId("legacy")).thenReturn(Optional.of(at(null)));

        callerIs("CUSTOMER", null);
        assertThat(service.getCurrentLocation("legacy")).isNotNull();
        assertThatThrownBy(() -> service.getCurrentLocation("own")).isInstanceOf(NotFoundException.class);

        callerIs("SERVICE", null);
        assertThat(service.getCurrentLocation("own")).isNotNull();
    }

    @Test
    void nearby_excludesOtherOrganizationsDrivers() {
        when(geoIndex.findNearbyDriverIds(12.9, 77.6, 5.0)).thenReturn(List.of("own", "legacy", "other"));
        when(locations.findByDriverIds(org.mockito.ArgumentMatchers.any())).thenReturn(java.util.Map.of(
                "own", at("org-a"), "legacy", at(null), "other", at("org-b")));

        callerIs("SERVICE", "org-a");
        assertThat(service.findNearby(12.9, 77.6, 5.0, null, null))
                .extracting("driverId").containsExactlyInAnyOrder("own", "legacy");

        callerIs("SERVICE", null);
        assertThat(service.findNearby(12.9, 77.6, 5.0, null, null)).hasSize(3);

        callerIs("CUSTOMER", null);
        assertThat(service.findNearby(12.9, 77.6, 5.0, null, null)).extracting("driverId").containsExactly("legacy");
    }

    @Test
    void removeDriver_ofAnotherOrganizationIsIgnored() {
        when(locations.findByDriverId("other")).thenReturn(Optional.of(at("org-b")));
        callerIs("DRIVER", "org-a");

        service.removeDriver("other");

        verify(locations, never()).delete("other");
        verify(geoIndex, never()).removeDriver("other");
    }

    @Test
    void removeDriver_ownIsRemoved() {
        when(locations.findByDriverId("own")).thenReturn(Optional.of(at("org-a")));
        callerIs("DRIVER", "org-a");

        service.removeDriver("own");

        verify(locations).delete("own");
    }

    @Test
    void liveFleet_organizationCallerSeesOwnAndLegacyOnly_withPagingOverTheVisibleSet() {
        long since = NOW.toEpochMilli() - 120_000L;
        when(active.findActiveSince(eq(since), eq(0L), org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(List.of("a", "x", "l", "b"));
        when(locations.findByDriverId("a")).thenReturn(Optional.of(at("org-a")));
        when(locations.findByDriverId("x")).thenReturn(Optional.of(at("org-b")));
        when(locations.findByDriverId("l")).thenReturn(Optional.of(at(null)));
        when(locations.findByDriverId("b")).thenReturn(Optional.of(at("org-a")));
        callerIs("ADMIN", "org-a");

        LiveDriversPage first = fleet.findLive(0, 2, null);
        LiveDriversPage second = fleet.findLive(1, 2, null);

        assertThat(first.items()).extracting("driverId").containsExactly("a", "l");
        assertThat(first.total()).isEqualTo(3L);
        assertThat(second.items()).extracting("driverId").containsExactly("b");
        verify(active, never()).countActiveSince(anyLong());
    }

    @Test
    void liveFleet_userWithoutOrganizationSeesLegacyOnly() {
        long since = NOW.toEpochMilli() - 120_000L;
        when(active.findActiveSince(eq(since), eq(0L), org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(List.of("a", "l"));
        when(locations.findByDriverId("a")).thenReturn(Optional.of(at("org-a")));
        when(locations.findByDriverId("l")).thenReturn(Optional.of(at(null)));
        callerIs("ADMIN", null);

        assertThat(fleet.findLive(null, null, null).items()).extracting("driverId").containsExactly("l");
    }

    @Test
    void tenantScope_serviceWithoutOrganizationAndNoCallerAreUnrestricted() {
        callerIs("SERVICE", null);
        assertThat(TenantAccess.scope().unrestricted()).isTrue();
        SecurityContextHolder.clearContext();
        assertThat(TenantAccess.scope().unrestricted()).isTrue();
        assertThat(TenantAccess.stamp()).isNull();
    }
}
