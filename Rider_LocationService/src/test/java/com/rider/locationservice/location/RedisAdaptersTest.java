package com.rider.locationservice.location;

import com.rider.locationservice.geo.DriverRedisKeys;
import com.rider.locationservice.geo.GeoIndexProperties;
import com.rider.locationservice.geo.H3CellKeys;
import com.rider.locationservice.geo.H3CoreConfig;
import com.rider.locationservice.geo.RedisH3GeoIndex;
import com.rider.locationservice.location.heartbeat.RedisDriverHeartbeatRepository;
import com.rider.locationservice.location.live.RedisActiveDriverRepository;
import com.rider.locationservice.location.repository.RedisDriverLocationRepository;
import com.rider.locationservice.location.repository.StoredLocation;
import com.uber.h3core.H3Core;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.RedisOperations;
import org.springframework.data.redis.core.SessionCallback;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.ZSetOperations;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The Redis adapters, exercised against a mocked template (no network). */
@SuppressWarnings({"unchecked", "rawtypes"})
class RedisAdaptersTest {

    private StringRedisTemplate redis;
    private HashOperations hash;
    private ZSetOperations<String, String> zset;
    private SetOperations<String, String> sets;
    private ValueOperations<String, String> values;

    @BeforeEach
    void setUp() {
        redis = mock(StringRedisTemplate.class);
        hash = mock(HashOperations.class);
        zset = mock(ZSetOperations.class);
        sets = mock(SetOperations.class);
        values = mock(ValueOperations.class);
        when(redis.opsForHash()).thenReturn(hash);
        when(redis.opsForZSet()).thenReturn(zset);
        when(redis.opsForSet()).thenReturn(sets);
        when(redis.opsForValue()).thenReturn(values);
    }

    // ── last-known location ──────────────────────────────────────────────

    @Test
    void locationFindParsesHash() {
        Map<Object, Object> entries = new HashMap<>();
        entries.put(DriverRedisKeys.FIELD_LAT, "1.5");
        entries.put(DriverRedisKeys.FIELD_LNG, "2.5");
        entries.put(DriverRedisKeys.FIELD_TIMESTAMP_MS, "77");
        entries.put(DriverRedisKeys.LOC_TENANT_FIELD, "org-a");
        when(hash.entries("driver:loc:d1")).thenReturn(entries);

        Optional<StoredLocation> found = new RedisDriverLocationRepository(redis).findByDriverId("d1");

        assertThat(found).contains(new StoredLocation(1.5, 2.5, 77L, "org-a"));
    }

    @Test
    void locationFindDefaultsMissingTimestampAndBlankTenant() {
        Map<Object, Object> entries = new HashMap<>();
        entries.put(DriverRedisKeys.FIELD_LAT, "1.5");
        entries.put(DriverRedisKeys.FIELD_LNG, "2.5");
        entries.put(DriverRedisKeys.LOC_TENANT_FIELD, " ");
        when(hash.entries("driver:loc:d1")).thenReturn(entries);

        StoredLocation s = new RedisDriverLocationRepository(redis).findByDriverId("d1").orElseThrow();

        assertThat(s.timestampMs()).isZero();
        assertThat(s.tenantId()).isNull();
    }

    @Test
    void locationFindIsEmptyForMissingOrIncompleteHash() {
        when(hash.entries("driver:loc:none")).thenReturn(Map.of());
        when(hash.entries("driver:loc:half")).thenReturn(Map.of(DriverRedisKeys.FIELD_LAT, "1"));
        RedisDriverLocationRepository repo = new RedisDriverLocationRepository(redis);

        assertThat(repo.findByDriverId("none")).isEmpty();
        assertThat(repo.findByDriverId("half")).isEmpty();
    }

    @Test
    void locationDeleteRemovesKey() {
        new RedisDriverLocationRepository(redis).delete("d1");

        verify(redis).delete("driver:loc:d1");
    }

    // ── heartbeat ────────────────────────────────────────────────────────

    @Test
    void heartbeatTouchLastSeenAndRemove() {
        RedisDriverHeartbeatRepository repo = new RedisDriverHeartbeatRepository(redis);
        repo.touch("d1", 123L);
        when(zset.score(DriverRedisKeys.LAST_PING_ZSET, "d1")).thenReturn(123.0);
        when(zset.score(DriverRedisKeys.LAST_PING_ZSET, "d2")).thenReturn(null);

        assertThat(repo.lastSeen("d1")).isEqualTo(OptionalLong.of(123L));
        assertThat(repo.lastSeen("d2")).isEmpty();
        repo.remove("d1");

        verify(zset).add(DriverRedisKeys.LAST_PING_ZSET, "d1", 123.0);
        verify(zset).remove(DriverRedisKeys.LAST_PING_ZSET, "d1");
    }

    @Test
    void heartbeatFindSilentSinceHandlesNull() {
        RedisDriverHeartbeatRepository repo = new RedisDriverHeartbeatRepository(redis);
        when(zset.rangeByScore(DriverRedisKeys.LAST_PING_ZSET, 0, 500, 0, 10)).thenReturn(Set.of("d1"));
        assertThat(repo.findSilentSince(500, 10)).containsExactly("d1");

        when(zset.rangeByScore(DriverRedisKeys.LAST_PING_ZSET, 0, 600, 0, 10)).thenReturn(null);
        assertThat(repo.findSilentSince(600, 10)).isEmpty();
    }

    // ── active drivers ───────────────────────────────────────────────────

    @Test
    void activeDriversFindAndCount() {
        RedisActiveDriverRepository repo = new RedisActiveDriverRepository(redis);
        when(zset.reverseRangeByScore(DriverRedisKeys.LAST_PING_ZSET, 5, Double.POSITIVE_INFINITY, 2, 3))
                .thenReturn(Set.of("d1"));
        when(zset.reverseRangeByScore(DriverRedisKeys.LAST_PING_ZSET, 6, Double.POSITIVE_INFINITY, 0, 3))
                .thenReturn(null);
        when(zset.count(DriverRedisKeys.LAST_PING_ZSET, 5, Double.POSITIVE_INFINITY)).thenReturn(4L);
        when(zset.count(DriverRedisKeys.LAST_PING_ZSET, 6, Double.POSITIVE_INFINITY)).thenReturn(null);

        assertThat(repo.findActiveSince(5, 2, 3)).containsExactly("d1");
        assertThat(repo.findActiveSince(6, 0, 3)).isEmpty();
        assertThat(repo.countActiveSince(5)).isEqualTo(4L);
        assertThat(repo.countActiveSince(6)).isZero();
    }

    // ── H3 geo index ─────────────────────────────────────────────────────

    private RedisH3GeoIndex geoIndex() {
        return new RedisH3GeoIndex(redis, new H3CoreConfig().h3Core(), new GeoIndexProperties());
    }

    @Test
    void removeDriverDropsMembershipAndPointer() {
        when(values.get(DriverRedisKeys.H3_DRIVER_CELL_PREFIX + "d1")).thenReturn("driver:h3:c");

        RedisH3GeoIndex index = geoIndex();
        index.removeDriver("d1");
        index.removeDriver("unknown");

        verify(sets).remove("driver:h3:c", "d1");
        verify(redis).delete(DriverRedisKeys.H3_DRIVER_CELL_PREFIX + "d1");
        verify(redis, never()).delete(DriverRedisKeys.H3_DRIVER_CELL_PREFIX + "unknown");
    }

    @Test
    void findNearbyUnionsEveryRingCellInOneCommand() {
        H3Core h3 = new H3CoreConfig().h3Core();
        long origin = h3.latLngToCell(17.3, 78.4, 7);
        int rings = H3CellKeys.ringSizeFor(2.0, 7);
        List<String> expectedKeys = h3.gridDisk(origin, rings).stream()
                .map(cell -> DriverRedisKeys.H3_CELL_KEY_PREFIX + cell).toList();
        when(sets.union(expectedKeys)).thenReturn(Set.of("d1", "d2"));

        List<String> ids = geoIndex().findNearbyDriverIds(17.3, 78.4, 2.0);

        assertThat(ids).containsExactlyInAnyOrder("d1", "d2");
        assertThat(expectedKeys).contains(DriverRedisKeys.H3_CELL_KEY_PREFIX + origin);
        verify(sets).union(expectedKeys);
        verify(sets, never()).members(any());
    }

    @Test
    void findNearbyTreatsNullUnionAsNoDrivers() {
        when(sets.union(org.mockito.ArgumentMatchers.<java.util.Collection<String>>any())).thenReturn(null);

        assertThat(geoIndex().findNearbyDriverIds(17.3, 78.4, 2.0)).isEmpty();
    }

    @Test
    void ringSizeCoversTheRadiusPlusOneRing() {
        assertThat(H3CellKeys.ringSizeFor(5.0, 7)).isEqualTo(6);
        assertThat(H3CellKeys.ringSizeFor(0.01, 15)).isEqualTo(2);
        assertThat(H3CellKeys.ringSizeFor(0.0, 7)).isEqualTo(1);
    }

    // ── batched position reads ──────────────────────────────────────────

    @Test
    void locationBatchReadPipelinesOneHmgetPerDriverAndSkipsMissing() {
        when(redis.executePipelined(any(SessionCallback.class))).thenReturn(List.of(
                java.util.Arrays.asList("1.5", "2.5", "77", "org-a"),
                java.util.Arrays.asList(null, null, null, null),
                java.util.Arrays.asList("3.5", "4.5", null, " ")));

        Map<String, StoredLocation> found = new RedisDriverLocationRepository(redis)
                .findByDriverIds(List.of("d1", "gone", "d3"));

        assertThat(found).containsOnlyKeys("d1", "d3");
        assertThat(found.get("d1")).isEqualTo(new StoredLocation(1.5, 2.5, 77L, "org-a"));
        assertThat(found.get("d3")).isEqualTo(new StoredLocation(3.5, 4.5, 0L, null));
    }

    @Test
    void locationBatchReadSendsTheExpectedCommands() {
        RedisOperations ops = mock(RedisOperations.class);
        HashOperations opsHash = mock(HashOperations.class);
        when(ops.opsForHash()).thenReturn(opsHash);
        when(redis.executePipelined(any(SessionCallback.class))).thenAnswer(inv -> {
            ((SessionCallback) inv.getArgument(0)).execute(ops);
            return List.of(List.of("1", "2", "3", "t"));
        });

        new RedisDriverLocationRepository(redis).findByDriverIds(List.of("d1"));

        verify(opsHash).multiGet("driver:loc:d1", List.of(DriverRedisKeys.FIELD_LAT, DriverRedisKeys.FIELD_LNG,
                DriverRedisKeys.FIELD_TIMESTAMP_MS, DriverRedisKeys.LOC_TENANT_FIELD));
    }

    @Test
    void locationBatchReadOfNoDriversMakesNoCall() {
        RedisDriverLocationRepository repo = new RedisDriverLocationRepository(redis);

        assertThat(repo.findByDriverIds(List.of())).isEmpty();
        assertThat(repo.findByDriverIds(null)).isEmpty();
        verify(redis, never()).executePipelined(any(SessionCallback.class));
    }

    @Test
    void locationBatchReadPropagatesRedisFailure() {
        when(redis.executePipelined(any(SessionCallback.class))).thenThrow(new IllegalStateException("redis down"));

        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> new RedisDriverLocationRepository(redis).findByDriverIds(List.of("d1")))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void findNearbyUsesDefaultEdgeForUnknownResolution() {
        GeoIndexProperties props = new GeoIndexProperties();
        props.setH3Resolution(15);
        RedisH3GeoIndex index = new RedisH3GeoIndex(redis, new H3CoreConfig().h3Core(), props);

        assertThat(index.findNearbyDriverIds(17.3, 78.4, 0.01)).isEmpty();
    }
}
