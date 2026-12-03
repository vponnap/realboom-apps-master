package com.rider.locationservice.location.repository;

import com.rider.locationservice.geo.DriverRedisKeys;
import com.rider.locationservice.geo.GeoIndexProperties;
import com.rider.locationservice.geo.H3CoreConfig;
import com.uber.h3core.H3Core;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * The per-ping writer sends exactly one script call carrying the same keys, values and lifetimes the separate commands
 * used. No real Redis is available to this project's tests (no embedded Redis or Testcontainers), so the script's
 * effect on Redis itself is checked by reading its text; see the hand-over note for the manual check against a Redis.
 */
@SuppressWarnings({"unchecked", "rawtypes"})
class RedisDriverPingWriterTest {

    private final H3Core h3 = new H3CoreConfig().h3Core();
    private StringRedisTemplate redis;
    private RedisDriverPingWriter writer;

    @BeforeEach
    void setUp() {
        redis = mock(StringRedisTemplate.class);
        writer = new RedisDriverPingWriter(redis, h3, new GeoIndexProperties());
    }

    private Object[] capturedArgs(ArgumentCaptor<List> keys) {
        ArgumentCaptor<Object> args = ArgumentCaptor.forClass(Object.class);
        verify(redis).execute(any(RedisScript.class), keys.capture(), args.capture(), args.capture(), args.capture(),
                args.capture(), args.capture(), args.capture(), args.capture(), args.capture(), args.capture(),
                args.capture());
        return args.getAllValues().toArray();
    }

    @Test
    void writesAllPingKeysInOneScriptCall() {
        writer.write(new DriverPingWrite("d1", 17.3, 78.4, 55L, "org-a", true, 1_000L));

        ArgumentCaptor<List> keys = ArgumentCaptor.forClass(List.class);
        Object[] args = capturedArgs(keys);
        String cell = DriverRedisKeys.H3_CELL_KEY_PREFIX + h3.latLngToCell(17.3, 78.4, 7);
        assertThat(keys.getValue()).containsExactly("driver:locfilter:d1", "driver:h3cell:d1", cell, "driver:loc:d1",
                DriverRedisKeys.LAST_PING_ZSET);
        assertThat(args).containsExactly("d1", "17.3", "78.4", "55", "org-a", "1", "1800", "86400", "86400", "1000");
        verifyNoMoreInteractions(redis);
    }

    @Test
    void blankOrMissingOrganizationAndUnfilteredPingAreFlagged() {
        writer.write(new DriverPingWrite("d1", 1.0, 2.0, 5L, " ", false, 9L));
        writer.write(new DriverPingWrite("d1", 1.0, 2.0, 5L, null, false, 9L));

        ArgumentCaptor<Object> args = ArgumentCaptor.forClass(Object.class);
        verify(redis, times(2)).execute(any(RedisScript.class), anyList(), args.capture(), args.capture(),
                args.capture(), args.capture(), args.capture(), args.capture(), args.capture(), args.capture(),
                args.capture(), args.capture());
        List<Object> all = args.getAllValues();
        assertThat(all.get(4)).isEqualTo("");
        assertThat(all.get(5)).isEqualTo("0");
        assertThat(all.get(14)).isEqualTo("");
    }

    @Test
    void redisFailureReachesTheCaller() {
        when(redis.execute(any(RedisScript.class), anyList(), any(), any(), any(), any(), any(), any(), any(), any(),
                any(), any())).thenThrow(new IllegalStateException("redis down"));

        assertThatThrownBy(() -> writer.write(new DriverPingWrite("d1", 1.0, 2.0, 5L, null, true, 9L)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void scriptKeepsTheSameCommandsKeysAndConditions() {
        String text = writer.script().getScriptAsString();

        assertThat(writer.script().getResultType()).isEqualTo(Long.class);
        assertThat(text)
                // anchor only when the filter ran
                .contains("if ARGV[6] == '1' then")
                .contains("redis.call('HSET', KEYS[1], 'lat', ARGV[2], 'lng', ARGV[3], 'timestampMs', ARGV[4])")
                .contains("redis.call('EXPIRE', KEYS[1], ARGV[7])")
                // leave the old cell only when the driver moved to another one
                .contains("local previousCell = redis.call('GET', KEYS[2])")
                .contains("if previousCell and previousCell ~= KEYS[3] then")
                .contains("redis.call('SREM', previousCell, ARGV[1])")
                .contains("redis.call('SADD', KEYS[3], ARGV[1])")
                .contains("redis.call('EXPIRE', KEYS[3], ARGV[8])")
                .contains("redis.call('SET', KEYS[2], KEYS[3], 'EX', ARGV[8])")
                // position, organization cleared when none
                .contains("redis.call('HSET', KEYS[4], 'lat', ARGV[2], 'lng', ARGV[3], 'timestampMs', ARGV[4])")
                .contains("redis.call('HDEL', KEYS[4], 'tenantId')")
                .contains("redis.call('HSET', KEYS[4], 'tenantId', ARGV[5])")
                .contains("redis.call('EXPIRE', KEYS[4], ARGV[9])")
                .contains("redis.call('ZADD', KEYS[5], ARGV[10], ARGV[1])");
    }
}
