package com.rider.locationservice.location;

import com.rider.locationservice.config.LocationSettings;
import com.rider.locationservice.geo.DriverRedisKeys;
import com.rider.locationservice.geo.FilteredLocation;
import com.rider.locationservice.geo.GeoIndex;
import com.rider.locationservice.geo.LocationFilterService;
import com.rider.locationservice.location.dto.DriverLocationResponse;
import com.rider.locationservice.location.dto.LocationPingRequest;
import com.rider.locationservice.location.dto.LocationPingResponse;
import com.rider.locationservice.location.dto.NearbyDriverResponse;
import com.rider.locationservice.location.heartbeat.DriverHeartbeatRepository;
import com.rider.locationservice.location.repository.DriverLocationRepository;
import com.rider.locationservice.location.repository.DriverPingWrite;
import com.rider.locationservice.location.repository.DriverPingWriter;
import com.rider.locationservice.location.repository.StoredLocation;
import com.rider.locationservice.location.service.DriverLocationService;
import com.rider.locationservice.security.AuthPrincipal;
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
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Ping response flags, nearby search (radius trim, ordering, candidates, limit) and removal. */
class DriverLocationServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

    private GeoIndex geo;
    private LocationFilterService filter;
    private LocationSettings settings;
    private DriverLocationRepository repo;
    private DriverPingWriter writer;
    private StringRedisTemplate redis;
    private DriverHeartbeatRepository heartbeat;
    private DriverLocationService service;

    @BeforeEach
    void setUp() {
        geo = mock(GeoIndex.class);
        filter = mock(LocationFilterService.class);
        settings = mock(LocationSettings.class);
        repo = mock(DriverLocationRepository.class);
        writer = mock(DriverPingWriter.class);
        redis = mock(StringRedisTemplate.class);
        heartbeat = mock(DriverHeartbeatRepository.class);
        service = new DriverLocationService(geo, filter, settings, repo, writer, redis, heartbeat, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static void callerIs(String role, String tenant) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(new AuthPrincipal("u", role, tenant), null, List.of()));
    }

    private LocationPingRequest request(Long ts) {
        LocationPingRequest r = new LocationPingRequest();
        r.setLatitude(12.9);
        r.setLongitude(77.6);
        r.setTimestamp(ts);
        return r;
    }

    @Test
    void rawPingIsAcceptedAsIsAndWrittenInOneCallWithInjectedClock() {
        when(filter.filter(eq("d1"), anyDouble(), anyDouble(), any(), anyLong())).thenReturn(new FilteredLocation(12.9, 77.6, true));
        callerIs("DRIVER", "org-a");

        LocationPingResponse res = service.ping("d1", request(5L));

        assertThat(res.isAccepted()).isTrue();
        assertThat(res.getReason()).isEqualTo(LocationConstants.REASON_ACCEPTED_RAW);
        assertThat(res.getTimestampMs()).isEqualTo(5L);
        verify(writer).write(new DriverPingWrite("d1", 12.9, 77.6, 5L, "org-a", true, NOW.toEpochMilli()));
        verify(heartbeat, never()).touch(any(), anyLong());
    }

    @Test
    void pingWhoseFilterFailedOpenLeavesTheAnchorAlone() {
        when(filter.filter(eq("d1"), anyDouble(), anyDouble(), any(), anyLong())).thenReturn(new FilteredLocation(12.9, 77.6));

        service.ping("d1", request(5L));

        verify(writer).write(new DriverPingWrite("d1", 12.9, 77.6, 5L, null, false, NOW.toEpochMilli()));
    }

    @Test
    void pingFailsWhenTheStoreCannotBeWritten() {
        when(filter.filter(eq("d1"), anyDouble(), anyDouble(), any(), anyLong())).thenReturn(new FilteredLocation(12.9, 77.6, true));
        org.mockito.Mockito.doThrow(new IllegalStateException("redis down")).when(writer).write(any());

        assertThatThrownBy(() -> service.ping("d1", request(5L))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void smoothedPingReportsBothRawAndStoredPositionAndDefaultsTimestamp() {
        when(filter.filter(eq("d1"), anyDouble(), anyDouble(), any(), anyLong())).thenReturn(new FilteredLocation(12.95, 77.6));

        LocationPingResponse res = service.ping("d1", request(null));

        assertThat(res.getReason()).isEqualTo(LocationConstants.REASON_SMOOTHED);
        assertThat(res.getRawLatitude()).isEqualTo(12.9);
        assertThat(res.getStoredLatitude()).isEqualTo(12.95);
        assertThat(res.getTimestampMs()).isPositive();
    }

    @Test
    void longitudeOnlySmoothingIsAlsoReported() {
        when(filter.filter(eq("d1"), anyDouble(), anyDouble(), any(), anyLong())).thenReturn(new FilteredLocation(12.9, 77.7));

        assertThat(service.ping("d1", request(1L)).getReason()).isEqualTo(LocationConstants.REASON_SMOOTHED);
    }

    @Test
    void currentLocationReturnedOrNotFound() {
        when(repo.findByDriverId("d1")).thenReturn(Optional.of(new StoredLocation(1.0, 2.0, 3L)));
        when(repo.findByDriverId("ghost")).thenReturn(Optional.empty());

        DriverLocationResponse r = service.getCurrentLocation("d1");

        assertThat(r.getLatitude()).isEqualTo(1.0);
        assertThat(r.getTimestampMs()).isEqualTo(3L);
        assertThatThrownBy(() -> service.getCurrentLocation("ghost")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void removeDriverClearsEveryStore() {
        when(repo.findByDriverId("d1")).thenReturn(Optional.of(new StoredLocation(1, 2, 3)));

        service.removeDriver("d1");

        verify(geo).removeDriver("d1");
        verify(repo).delete("d1");
        verify(heartbeat).remove("d1");
        verify(redis).delete(DriverRedisKeys.LOCATION_FILTER_PREFIX + "d1");
    }

    @Test
    void removeDriverOfAnotherOrganizationIsANoOp() {
        callerIs("DRIVER", "org-a");
        when(repo.findByDriverId("d1")).thenReturn(Optional.of(new StoredLocation(1, 2, 3, "org-b")));

        service.removeDriver("d1");

        verify(geo, never()).removeDriver(any());
        verify(repo, never()).delete(any());
    }

    @Test
    void nearbyTrimsOutsideRadiusSortsByDistanceAndSkipsExpiredPositions() {
        when(settings.surgeRadiusKm()).thenReturn(5.0);
        when(geo.findNearbyDriverIds(0.0, 0.0, 5.0)).thenReturn(List.of("far", "near", "mid", "expired"));
        when(repo.findByDriverIds(any())).thenReturn(Map.of(
                "far", new StoredLocation(0.0, 0.5, 1),
                "near", new StoredLocation(0.0, 0.01, 1),
                "mid", new StoredLocation(0.0, 0.03, 1)));

        List<NearbyDriverResponse> out = service.findNearby(0.0, 0.0, null, null, null);

        assertThat(out).extracting(NearbyDriverResponse::getDriverId).containsExactly("near", "mid");
        assertThat(out.get(0).getDistanceKm()).isEqualTo(1.11);
    }

    @Test
    void nearbyHonoursCandidateSetExplicitRadiusAndLimit() {
        when(geo.findNearbyDriverIds(0.0, 0.0, 10.0)).thenReturn(List.of("a", "b", "c"));
        when(repo.findByDriverIds(any())).thenReturn(Map.of(
                "a", new StoredLocation(0.0, 0.01, 1),
                "b", new StoredLocation(0.0, 0.02, 1),
                "c", new StoredLocation(0.0, 0.03, 1)));

        assertThat(service.findNearby(0.0, 0.0, 10.0, Set.of("a", "b"), null)).extracting(NearbyDriverResponse::getDriverId)
                .containsExactly("a", "b");
        assertThat(service.findNearby(0.0, 0.0, 10.0, Set.of(), 2)).hasSize(2);
        assertThat(service.findNearby(0.0, 0.0, 10.0, null, 0)).hasSize(3);
        assertThat(service.findNearby(0.0, 0.0, 10.0, null, 5)).hasSize(3);
    }

    @Test
    void nearbyHidesOtherOrganizationsDrivers() {
        callerIs("CUSTOMER", "org-a");
        when(geo.findNearbyDriverIds(0.0, 0.0, 10.0)).thenReturn(List.of("mine", "theirs"));
        when(repo.findByDriverIds(any())).thenReturn(Map.of(
                "mine", new StoredLocation(0.0, 0.01, 1, "org-a"),
                "theirs", new StoredLocation(0.0, 0.01, 1, "org-b")));

        assertThat(service.findNearby(0.0, 0.0, 10.0, null, null)).extracting(NearbyDriverResponse::getDriverId)
                .containsExactly("mine");
    }

    @Test
    void nearbyReadsEveryPositionInOneBatchAndLimitKeepsTheNearest() {
        when(geo.findNearbyDriverIds(0.0, 0.0, 10.0)).thenReturn(List.of("c", "a", "b"));
        when(repo.findByDriverIds(any())).thenReturn(Map.of(
                "a", new StoredLocation(0.0, 0.01, 1),
                "b", new StoredLocation(0.0, 0.02, 1),
                "c", new StoredLocation(0.0, 0.03, 1)));

        assertThat(service.findNearby(0.0, 0.0, 10.0, null, 2)).extracting(NearbyDriverResponse::getDriverId)
                .containsExactly("a", "b");
        verify(repo).findByDriverIds(List.of("c", "a", "b"));
        verify(repo, never()).findByDriverId(any());
    }

    @Test
    void nearbyWithNoDriversInRangeIsEmpty() {
        when(geo.findNearbyDriverIds(0.0, 0.0, 10.0)).thenReturn(List.of());
        when(repo.findByDriverIds(any())).thenReturn(Map.of());

        assertThat(service.findNearby(0.0, 0.0, 10.0, null, 5)).isEmpty();
    }
}
