package com.rider.rideservice.trip;

import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.rideservice.client.LocationServiceClient;
import com.rider.rideservice.client.dto.DriverPosition;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.trip.dto.LocationFixRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Location's ping first, then the app's fix, each only when fresh (contract section 7.1); a Location outage is "no ping". */
class DriverPositionResolverTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
    private static final Instant NOW = Instant.parse("2026-11-04T10:00:00Z");

    private LocationServiceClient location;
    private DriverPositionResolver resolver;
    private RideRequestEntity ride;

    @BeforeEach
    void setUp() {
        location = mock(LocationServiceClient.class);
        resolver = new DriverPositionResolver(location, Clock.fixed(NOW, ZONE));
        ride = RideRequestEntity.builder().id("r1").driverId("d1").tenantId("org-a").build();
    }

    private static LocationFixRequest fix(String capturedAt) {
        return new LocationFixRequest(12.5, 77.5, 8.0, capturedAt, null, null);
    }

    @Test
    void aFreshLocationPingWins_overTheAppsFix() {
        when(location.getDriverPosition("d1", "org-a"))
                .thenReturn(Optional.of(new DriverPosition("d1", 1.0, 2.0, NOW.minusSeconds(10).toEpochMilli())));

        ResolvedPosition p = resolver.resolve(ride, fix(NOW.toString()), 60);

        assertThat(p.source()).isEqualTo(PositionSource.LOCATION);
        assertThat(p.lat()).isEqualTo(1.0);
        assertThat(p.ageSeconds()).isEqualTo(10L);
    }

    @Test
    void aStaleLocationPing_fallsBackToAFreshFix() {
        when(location.getDriverPosition("d1", "org-a"))
                .thenReturn(Optional.of(new DriverPosition("d1", 1.0, 2.0, NOW.minusSeconds(120).toEpochMilli())));

        ResolvedPosition p = resolver.resolve(ride, fix(NOW.minusSeconds(20).toString()), 60);

        assertThat(p.source()).isEqualTo(PositionSource.CLIENT);
        assertThat(p.lat()).isEqualTo(12.5);
        assertThat(p.ageSeconds()).isEqualTo(20L);
    }

    @Test
    void locationDown_usesTheFix_andWithoutAFixThereIsNoPosition() {
        when(location.getDriverPosition("d1", "org-a")).thenThrow(new DownstreamUnavailableException("location",
                DownstreamUnavailableException.Reason.CIRCUIT_OPEN, null));

        assertThat(resolver.resolve(ride, fix(NOW.toString()), 60).source()).isEqualTo(PositionSource.CLIENT);
        assertThat(resolver.resolve(ride, null, 60).known()).isFalse();
        assertThat(resolver.resolve(ride, LocationFixRequest.empty(), 60).source()).isEqualTo(PositionSource.NONE);
    }

    @Test
    void aStaleOrFutureOrUnreadableFix_isNotUsed() {
        when(location.getDriverPosition("d1", "org-a")).thenReturn(Optional.empty());

        assertThat(resolver.resolve(ride, fix(NOW.minusSeconds(61).toString()), 60).known()).isFalse();
        assertThat(resolver.resolve(ride, fix(NOW.plusSeconds(120).toString()), 60).known()).isFalse();
        assertThat(resolver.resolve(ride, fix("yesterday"), 60).known()).isFalse();
        assertThat(resolver.resolve(ride, fix(null), 60).known()).isFalse();
    }

    @Test
    void aSlightlyFutureFix_withinTheClockSkew_isUsedWithAgeZero() {
        when(location.getDriverPosition("d1", "org-a")).thenReturn(Optional.empty());

        ResolvedPosition p = resolver.resolve(ride, fix(NOW.plusSeconds(10).toString()), 60);

        assertThat(p.source()).isEqualTo(PositionSource.CLIENT);
        assertThat(p.ageSeconds()).isZero();
    }

    @Test
    void aZoneLessCapturedAt_isReadInTheBusinessZone_andAnOffsetIsHonoured() {
        when(location.getDriverPosition("d1", "org-a")).thenReturn(Optional.empty());

        // 15:29:30 in Asia/Kolkata == 09:59:30Z, 30 s before NOW
        assertThat(resolver.resolve(ride, fix("2026-11-04T15:29:30"), 60).ageSeconds()).isEqualTo(30L);
        assertThat(resolver.resolve(ride, fix("2026-11-04T15:29:45+05:30"), 60).ageSeconds()).isEqualTo(15L);
    }

    @Test
    void aRideWithoutDriver_neverAsksLocation() {
        ride.setDriverId(null);

        assertThat(resolver.resolve(ride, fix(NOW.toString()), 60).source()).isEqualTo(PositionSource.CLIENT);
        verify(location, never()).getDriverPosition(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void aLocationPingWithoutTimestamp_isNotTrusted() {
        when(location.getDriverPosition("d1", "org-a")).thenReturn(Optional.of(new DriverPosition("d1", 1.0, 2.0, null)));

        assertThat(resolver.resolve(ride, null, 60).known()).isFalse();
    }
}
