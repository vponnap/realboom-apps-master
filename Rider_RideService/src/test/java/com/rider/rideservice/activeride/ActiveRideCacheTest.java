package com.rider.rideservice.activeride;

import com.rider.rideservice.model.RideStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@SuppressWarnings({"unchecked", "rawtypes"})
class ActiveRideCacheTest {

    private static final Instant NOW = Instant.parse("2026-11-02T10:00:00Z");

    private StringRedisTemplate redis;
    private ValueOperations<String, String> values;
    private HashOperations hashes;
    private ActiveRideCacheProperties properties;
    private ActiveRideCache cache;

    @BeforeEach
    void setUp() {
        redis = mock(StringRedisTemplate.class);
        values = mock(ValueOperations.class);
        hashes = mock(HashOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(redis.opsForHash()).thenReturn(hashes);
        properties = new ActiveRideCacheProperties();
        cache = new ActiveRideCache(redis, properties, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void defaultLifetimeIsWithinFiveToTenSeconds() {
        assertThat(properties.getTtl()).isBetween(Duration.ofSeconds(5), Duration.ofSeconds(10));
    }

    @Test
    void rideSnapshotRoundTripsWithTheConfiguredLifetime() {
        properties.setTtl(Duration.ofSeconds(6));
        cache.putRide(new RideAccessSnapshot("r1", RideStatus.RIDE_STARTED, "c1", "d1", "org-a"));

        verify(values).set("ride:access:r1", "RIDE_STARTED|c1|d1|org-a||||false", Duration.ofSeconds(6));

        when(values.get("ride:access:r1")).thenReturn("RIDE_STARTED|c1|d1|org-a||||false");
        assertThat(cache.findRide("r1")).contains(new RideAccessSnapshot("r1", RideStatus.RIDE_STARTED, "c1", "d1", "org-a"));
    }

    @Test
    void pickupCityAndNearbyFlagRoundTrip() {
        RideAccessSnapshot snapshot = new RideAccessSnapshot("r1", RideStatus.DRIVER_ARRIVING, "c1", "d1", "org-a",
                12.9716, 77.5946, "BLR", true);
        cache.putRide(snapshot);
        verify(values).set("ride:access:r1", "DRIVER_ARRIVING|c1|d1|org-a|12.9716|77.5946|BLR|true", properties.getTtl());

        when(values.get("ride:access:r1")).thenReturn("DRIVER_ARRIVING|c1|d1|org-a|12.9716|77.5946|BLR|true");
        assertThat(cache.findRide("r1")).contains(snapshot);
    }

    @Test
    void anEntryInTheOlderFourFieldFormIsAMiss() {
        when(values.get("ride:access:r1")).thenReturn("RIDE_STARTED|c1|d1|org-a");
        when(values.get("ride:access:r2")).thenReturn("RIDE_STARTED|c1|d1|org-a|x|77.5|BLR|false");

        assertThat(cache.findRide("r1")).isEmpty();
        assertThat(cache.findRide("r2")).isEmpty();
    }

    @Test
    void nullFieldsAreKeptAsNull() {
        cache.putRide(new RideAccessSnapshot("r1", null, null, null, null));
        verify(values).set("ride:access:r1", "|||||||false", properties.getTtl());

        when(values.get("ride:access:r1")).thenReturn("|||||||false");
        assertThat(cache.findRide("r1")).contains(new RideAccessSnapshot("r1", null, null, null, null));
    }

    @Test
    void corruptRideEntryIsAMiss() {
        when(values.get("ride:access:a")).thenReturn("NOT_A_STATUS|c|d|t");
        when(values.get("ride:access:b")).thenReturn("too|few");

        assertThat(cache.findRide("a")).isEmpty();
        assertThat(cache.findRide("b")).isEmpty();
        assertThat(cache.findRide("missing")).isEmpty();
    }

    @Test
    void driverEntryCarriesItsOwnExpiry() {
        properties.setTtl(Duration.ofSeconds(8));
        cache.putDriverActiveRide("d1", "org-a", "r9");
        cache.putDriverActiveRide("d2", "*", null);

        long expiresAt = NOW.toEpochMilli() + 8000;
        verify(hashes).put("ride:driver-active:d1", "org-a", expiresAt + "|r9");
        verify(hashes).put("ride:driver-active:d2", "*", expiresAt + "|");
        verify(redis).expire("ride:driver-active:d1", Duration.ofSeconds(8));

        when(hashes.get("ride:driver-active:d1", "org-a")).thenReturn(expiresAt + "|r9");
        when(hashes.get("ride:driver-active:d2", "*")).thenReturn(expiresAt + "|");
        when(hashes.get("ride:driver-active:d3", "*")).thenReturn(NOW.toEpochMilli() + "|r1");
        when(hashes.get("ride:driver-active:d4", "*")).thenReturn("junk");
        when(hashes.get("ride:driver-active:d5", "*")).thenReturn("x|r1");

        assertThat(cache.findDriverActiveRide("d1", "org-a")).contains(new ActiveRideCache.CachedActiveRide("r9"));
        assertThat(cache.findDriverActiveRide("d2", "*")).contains(new ActiveRideCache.CachedActiveRide(null));
        assertThat(cache.findDriverActiveRide("d3", "*")).as("expired").isEmpty();
        assertThat(cache.findDriverActiveRide("d4", "*")).isEmpty();
        assertThat(cache.findDriverActiveRide("d5", "*")).isEmpty();
        assertThat(cache.findDriverActiveRide("d6", "*")).isEmpty();
    }

    @Test
    void evictDeletesTheRideAndEveryNamedDriverInOneCommand() {
        cache.evict("r1", Arrays.asList("d1", null, " ", "d1", "d2"));

        verify(redis).delete(List.of("ride:access:r1", "ride:driver-active:d1", "ride:driver-active:d2"));
    }

    @Test
    void evictWithNothingToDeleteSendsNothing() {
        cache.evict(null, List.of());

        verify(redis, never()).delete(any(java.util.Collection.class));
    }

    @Test
    void disabledCacheNeverTouchesRedis() {
        properties.setEnabled(false);

        assertThat(cache.findRide("r1")).isEmpty();
        assertThat(cache.findDriverActiveRide("d1", "*")).isEmpty();
        cache.putRide(new RideAccessSnapshot("r1", RideStatus.RIDE_STARTED, "c", "d", null));
        cache.putDriverActiveRide("d1", "*", "r1");

        verifyNoInteractions(redis);
    }

    @Test
    void redisFailuresFallBackToMissesAndNoOps() {
        when(values.get(anyString())).thenThrow(new IllegalStateException("down"));
        when(hashes.get(anyString(), any())).thenThrow(new IllegalStateException("down"));
        doThrow(new IllegalStateException("down")).when(values).set(anyString(), anyString(), any(Duration.class));
        doThrow(new IllegalStateException("down")).when(hashes).put(anyString(), any(), any());
        when(redis.delete(any(java.util.Collection.class))).thenThrow(new IllegalStateException("down"));

        assertThat(cache.findRide("r1")).isEmpty();
        assertThat(cache.findDriverActiveRide("d1", "*")).isEmpty();
        cache.putRide(new RideAccessSnapshot("r1", RideStatus.RIDE_STARTED, "c", "d", null));
        cache.putDriverActiveRide("d1", "*", "r1");
        cache.evict("r1", List.of("d1"));
    }
}
