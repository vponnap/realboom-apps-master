package com.rider.locationservice.location.heartbeat;

import com.rider.locationservice.geo.FilteredLocation;
import com.rider.locationservice.geo.GeoIndex;
import com.rider.locationservice.geo.GeoIndexProperties;
import com.rider.locationservice.geo.LocationFilterProperties;
import com.rider.locationservice.config.LocationSettings;
import com.rider.locationservice.geo.LocationFilterService;
import com.rider.locationservice.location.dto.LocationPingRequest;
import com.rider.locationservice.location.repository.DriverLocationRepository;
import com.rider.locationservice.location.repository.DriverPingWriter;
import com.rider.locationservice.location.service.DriverLocationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Sweeper behaviour with a controllable clock, an in-memory heartbeat store and a scripted Dispatch. */
class StaleDriverSweeperTest {

    /** Clock that only moves when advanced. */
    static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-01-01T10:00:00Z");

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    /** In-memory stand-in for the Redis sorted set. */
    static final class InMemoryHeartbeats implements DriverHeartbeatRepository {
        final Map<String, Long> seen = new HashMap<>();

        @Override
        public void touch(String driverId, long epochMs) {
            seen.put(driverId, epochMs);
        }

        @Override
        public OptionalLong lastSeen(String driverId) {
            Long v = seen.get(driverId);
            return v == null ? OptionalLong.empty() : OptionalLong.of(v);
        }

        @Override
        public List<String> findSilentSince(long cutoffMs, int limit) {
            return seen.entrySet().stream().filter(e -> e.getValue() <= cutoffMs)
                    .sorted(Map.Entry.comparingByValue()).limit(limit).map(Map.Entry::getKey)
                    .collect(Collectors.toList());
        }

        @Override
        public void remove(String driverId) {
            seen.remove(driverId);
        }
    }

    private MutableClock clock;
    private InMemoryHeartbeats heartbeats;
    private DriverStatusGateway gateway;
    private DriverLocationService locationService;
    private HeartbeatProperties properties;
    private StaleDriverSweeper sweeper;
    private final List<String> askedDispatch = new ArrayList<>();

    @BeforeEach
    void setUp() {
        clock = new MutableClock();
        heartbeats = new InMemoryHeartbeats();
        gateway = mock(DriverStatusGateway.class);
        locationService = mock(DriverLocationService.class);
        properties = new HeartbeatProperties();
        sweeper = new StaleDriverSweeper(heartbeats, gateway, locationService, properties,
                new LocationSettings(properties, new GeoIndexProperties(), new LocationFilterProperties()), clock);
        when(gateway.markOfflineIfAvailable(any())).thenAnswer(inv -> {
            askedDispatch.add(inv.getArgument(0));
            return StaleDriverOutcome.MARKED_OFFLINE;
        });
    }

    @Test
    void defaultThresholdIsThreeMinutes() {
        assertThat(properties.getStaleAfterSeconds()).isEqualTo(180);
    }

    @Test
    void driverSilentBeyondThresholdIsMarkedOfflineAndRemovedFromGeoIndex() {
        heartbeats.touch("d1", clock.millis());

        clock.advance(Duration.ofSeconds(181));
        int removed = sweeper.sweep();

        assertThat(removed).isEqualTo(1);
        verify(gateway).markOfflineIfAvailable("d1");
        verify(locationService).removeDriver("d1");
    }

    @Test
    void driverStillWithinThresholdIsLeftAlone() {
        heartbeats.touch("d1", clock.millis());

        clock.advance(Duration.ofSeconds(179));
        int removed = sweeper.sweep();

        assertThat(removed).isZero();
        verify(gateway, never()).markOfflineIfAvailable(any());
        verify(locationService, never()).removeDriver(any());
    }

    @Test
    void driverWhoPingedAgainIsNotSwept() {
        heartbeats.touch("d1", clock.millis());
        clock.advance(Duration.ofSeconds(170));
        heartbeats.touch("d1", clock.millis());
        clock.advance(Duration.ofSeconds(100));

        assertThat(sweeper.sweep()).isZero();
        verify(gateway, never()).markOfflineIfAvailable(any());
    }

    @Test
    void busyOrOnTripDriverIsNeverTouched() {
        heartbeats.touch("busy", clock.millis());
        when(gateway.markOfflineIfAvailable("busy")).thenReturn(StaleDriverOutcome.ACTIVE);

        clock.advance(Duration.ofMinutes(10));
        int removed = sweeper.sweep();

        assertThat(removed).isZero();
        verify(locationService, never()).removeDriver("busy");
        assertThat(heartbeats.lastSeen("busy")).isPresent();
    }

    @Test
    void dispatchOutageLeavesDriverForNextSweep() {
        heartbeats.touch("d1", clock.millis());
        when(gateway.markOfflineIfAvailable("d1")).thenReturn(StaleDriverOutcome.UNAVAILABLE);

        clock.advance(Duration.ofMinutes(5));

        assertThat(sweeper.sweep()).isZero();
        verify(locationService, never()).removeDriver(any());
    }

    @Test
    void dispatchOutageStopsTheSweepAfterTheFirstFailedCall() {
        heartbeats.touch("d1", clock.millis());
        heartbeats.touch("d2", clock.millis());
        heartbeats.touch("d3", clock.millis());
        when(gateway.markOfflineIfAvailable(any())).thenThrow(new com.railcab.resilient.DownstreamUnavailableException(
                "dispatch-service", com.railcab.resilient.DownstreamUnavailableException.Reason.CIRCUIT_OPEN, null));

        clock.advance(Duration.ofMinutes(5));

        assertThat(sweeper.sweep()).isZero();
        verify(gateway, org.mockito.Mockito.times(1)).markOfflineIfAvailable(any());
        verify(locationService, never()).removeDriver(any());
        assertThat(heartbeats.seen).hasSize(3);
    }

    @Test
    void alreadyOfflineAndUnknownDriversAreCleanedFromTheIndex() {
        heartbeats.touch("off", clock.millis());
        heartbeats.touch("ghost", clock.millis());
        when(gateway.markOfflineIfAvailable("off")).thenReturn(StaleDriverOutcome.ALREADY_OFFLINE);
        when(gateway.markOfflineIfAvailable("ghost")).thenReturn(StaleDriverOutcome.UNKNOWN);

        clock.advance(Duration.ofMinutes(5));

        assertThat(sweeper.sweep()).isEqualTo(2);
        verify(locationService).removeDriver("off");
        verify(locationService).removeDriver("ghost");
    }

    @Test
    void scheduledSweepSwallowsFailuresAndHonoursTheSwitch() {
        heartbeats.touch("d1", clock.millis());
        clock.advance(Duration.ofMinutes(5));
        properties.setEnabled(false);

        sweeper.scheduledSweep();
        verify(gateway, never()).markOfflineIfAvailable(any());

        properties.setEnabled(true);
        when(gateway.markOfflineIfAvailable(any())).thenThrow(new IllegalStateException("boom"));
        sweeper.scheduledSweep();
    }

    @Test
    void pingRefreshesTheHeartbeatWithServerTime() {
        GeoIndex geoIndex = mock(GeoIndex.class);
        LocationFilterService filter = mock(LocationFilterService.class);
        DriverLocationRepository locations = mock(DriverLocationRepository.class);
        when(filter.filter(any(), anyDouble(), anyDouble(), any(), anyLong()))
                .thenReturn(new FilteredLocation(12.9, 77.6));
        // The ping's single Redis write carries the heartbeat; this fake applies just that part of it.
        DriverPingWriter writer = write -> heartbeats.touch(write.driverId(), write.receivedAtMs());
        DriverLocationService real = new DriverLocationService(geoIndex, filter,
                new LocationSettings(new HeartbeatProperties(), new GeoIndexProperties(), new LocationFilterProperties()),
                locations, writer, mock(StringRedisTemplate.class), heartbeats, clock);
        LocationPingRequest ping = new LocationPingRequest();
        ping.setLatitude(12.9);
        ping.setLongitude(77.6);

        real.ping("d9", ping);

        assertThat(heartbeats.lastSeen("d9")).hasValue(clock.millis());
    }
}
