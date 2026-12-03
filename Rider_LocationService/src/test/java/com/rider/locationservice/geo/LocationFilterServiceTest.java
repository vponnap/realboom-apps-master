package com.rider.locationservice.geo;

import com.rider.locationservice.config.LocationSettings;
import com.rider.locationservice.location.heartbeat.HeartbeatProperties;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit test for the GPS noise filter's core behavior: it never hard-rejects an implausible jump
 * (it "fails open" and always returns a usable point), but it damps the jump far more heavily
 * than a normal, plausible movement between pings — mirroring the monolith's LocationFilterService.
 * Redis is mocked so this runs without a live Redis instance.
 */
class LocationFilterServiceTest {

    private StringRedisTemplate redisTemplate;
    private HashOperations<String, Object, Object> hashOps;
    private final Map<String, Map<Object, Object>> fakeHashStore = new HashMap<>();

    private LocationFilterService filterService;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        hashOps = mock(HashOperations.class);
        when(redisTemplate.opsForHash()).thenReturn(hashOps);

        when(hashOps.entries(any(String.class))).thenAnswer(invocation -> {
            String key = invocation.getArgument(0);
            return fakeHashStore.getOrDefault(key, Map.of());
        });

        LocationFilterProperties properties = new LocationFilterProperties();
        properties.setEnabled(true);
        properties.setMaxPlausibleSpeedKmh(150.0);

        filterService = new LocationFilterService(redisTemplate, properties,
                new LocationSettings(new HeartbeatProperties(), new GeoIndexProperties(), properties));
    }

    /**
     * Runs the filter, then stores the anchor the way the per-ping Redis script does when the filter asks for it
     * (the filter itself only reads).
     */
    private FilteredLocation ping(String driverId, double lat, double lng, Double accuracy, long timestampMs) {
        FilteredLocation result = filterService.filter(driverId, lat, lng, accuracy, timestampMs);
        if (result.storeAsAnchor()) {
            fakeHashStore.put(DriverRedisKeys.LOCATION_FILTER_PREFIX + driverId, new HashMap<>(Map.of(
                    DriverRedisKeys.FIELD_LAT, String.valueOf(result.latitude()),
                    DriverRedisKeys.FIELD_LNG, String.valueOf(result.longitude()),
                    DriverRedisKeys.FIELD_TIMESTAMP_MS, String.valueOf(timestampMs))));
        }
        return result;
    }

    @Test
    void filterOnlyReadsAndAsksForTheAnchorToBeStored() {
        FilteredLocation first = filterService.filter("driver-9", 12.9716, 77.5946, 10.0, 1_000_000L);

        assertThat(first.storeAsAnchor()).isTrue();
        verify(hashOps, never()).putAll(any(), anyMap());
        verify(redisTemplate, never()).expire(any(), any(java.time.Duration.class));
    }

    @Test
    void redisReadFailurePassesRawPingThroughWithoutMovingTheAnchor() {
        when(hashOps.entries("driver:locfilter:broken")).thenThrow(new IllegalStateException("redis down"));

        FilteredLocation result = filterService.filter("broken", 1.5, 2.5, 10.0, 1L);

        assertThat(result.latitude()).isEqualTo(1.5);
        assertThat(result.longitude()).isEqualTo(2.5);
        assertThat(result.storeAsAnchor()).isFalse();
    }

    @Test
    void firstPingForADriverPassesThroughUnmodified() {
        FilteredLocation result = ping("driver-1", 12.9716, 77.5946, 10.0,
                1_000_000L);

        assertThat(result.latitude()).isEqualTo(12.9716);
        assertThat(result.longitude()).isEqualTo(77.5946);
    }

    @Test
    void plausibleMovementIsSmoothedButTracksCloselyTowardTheNewPoint() {
        // Anchor at a point, then a second ping ~50m away one second later (~180 km/h implied —
        // still let's pick something clearly under the 150 km/h threshold): use a smaller offset.
        ping("driver-2", 12.9716, 77.5946, 10.0, 1_000_000L);

        double newLat = 12.9720; // ~44m north
        FilteredLocation result = ping("driver-2", newLat, 77.5946, 10.0,
                1_002_000L); // 2 seconds later => ~80 km/h implied, plausible

        // Filtered point should have moved meaningfully toward the new point (alpha not damped).
        double movedFraction = (result.latitude() - 12.9716) / (newLat - 12.9716);
        assertThat(movedFraction).isGreaterThan(0.3);
    }

    @Test
    void implausibleJumpIsHeavilyDampedRatherThanRejectedOrAppliedRaw() {
        // Anchor at a point, then a ping ~50km away 1 second later => ~180,000 km/h implied speed,
        // far above the 150 km/h plausibility threshold.
        ping("driver-3", 12.9716, 77.5946, 10.0, 1_000_000L);

        double jumpLat = 13.4200; // roughly 50km north
        FilteredLocation implausible = ping("driver-3", jumpLat, 77.5946, 10.0,
                1_001_000L); // 1 second later

        // Never hard-rejected: still returns a point, not null/an exception.
        assertThat(implausible).isNotNull();

        // But damped heavily (alpha *= 0.2) — the filtered point should have moved only a small
        // fraction of the way toward the implausible jump target, unlike a plausible movement
        // (which moves ~5x further for the same reported accuracy).
        double movedFraction = (implausible.latitude() - 12.9716) / (jumpLat - 12.9716);
        assertThat(movedFraction).isLessThan(0.25);
    }

    @Test
    void disabledFilterPassesRawPingThroughAlways() {
        LocationFilterProperties disabled = new LocationFilterProperties();
        disabled.setEnabled(false);
        LocationFilterService disabledFilterService = new LocationFilterService(redisTemplate, disabled,
                new LocationSettings(new HeartbeatProperties(), new GeoIndexProperties(), disabled));

        FilteredLocation result = disabledFilterService.filter("driver-4", 1.23, 4.56, 10.0, 1L);

        assertThat(result.latitude()).isEqualTo(1.23);
        assertThat(result.longitude()).isEqualTo(4.56);
        assertThat(result.storeAsAnchor()).isFalse();
        verify(hashOps, never()).entries(any());
    }
}
