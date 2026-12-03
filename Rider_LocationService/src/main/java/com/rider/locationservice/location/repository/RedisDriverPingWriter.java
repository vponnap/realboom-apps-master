package com.rider.locationservice.location.repository;

import com.rider.locationservice.geo.DriverRedisKeys;
import com.rider.locationservice.geo.GeoConstants;
import com.rider.locationservice.geo.GeoIndexProperties;
import com.rider.locationservice.geo.H3CellKeys;
import com.rider.locationservice.location.LocationConstants;
import com.uber.h3core.H3Core;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.scripting.support.ResourceScriptSource;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Redis {@link DriverPingWriter}: one Lua script ({@value LocationConstants#PING_SCRIPT_PATH}) replaces the ten or
 * eleven separate commands a ping used to send (filter anchor HSET+EXPIRE, pointer GET, SREM, SADD, EXPIRE, SET,
 * position HSET, HDEL/HSET, EXPIRE, heartbeat ZADD). Keys, values and lifetimes are unchanged. Spring sends the script
 * by its SHA (EVALSHA) and falls back to EVAL the first time a Redis has not seen it.
 */
@Repository
public class RedisDriverPingWriter implements DriverPingWriter {

    private final StringRedisTemplate redisTemplate;
    private final H3Core h3Core;
    private final GeoIndexProperties geoIndexProperties;
    private final RedisScript<Long> script;

    public RedisDriverPingWriter(StringRedisTemplate redisTemplate, H3Core h3Core, GeoIndexProperties geoIndexProperties) {
        this.redisTemplate = redisTemplate;
        this.h3Core = h3Core;
        this.geoIndexProperties = geoIndexProperties;
        DefaultRedisScript<Long> pingScript = new DefaultRedisScript<>();
        pingScript.setScriptSource(new ResourceScriptSource(new ClassPathResource(LocationConstants.PING_SCRIPT_PATH)));
        pingScript.setResultType(Long.class);
        this.script = pingScript;
    }

    @Override
    public void write(DriverPingWrite ping) {
        String driverId = ping.driverId();
        String cellKey = H3CellKeys.cellKey(h3Core, geoIndexProperties.getH3Resolution(), ping.latitude(), ping.longitude());
        List<String> keys = List.of(
                DriverRedisKeys.LOCATION_FILTER_PREFIX + driverId,
                DriverRedisKeys.H3_DRIVER_CELL_PREFIX + driverId,
                cellKey,
                DriverRedisKeys.LOC_HASH_PREFIX + driverId,
                DriverRedisKeys.LAST_PING_ZSET);
        String tenantId = ping.tenantId() == null || ping.tenantId().isBlank()
                ? LocationConstants.SCRIPT_NO_TENANT
                : ping.tenantId();
        redisTemplate.execute(script, keys,
                driverId,
                String.valueOf(ping.latitude()),
                String.valueOf(ping.longitude()),
                String.valueOf(ping.timestampMs()),
                tenantId,
                ping.storeFilterAnchor() ? LocationConstants.SCRIPT_TRUE : LocationConstants.SCRIPT_FALSE,
                String.valueOf(GeoConstants.FILTER_ANCHOR_TTL.toSeconds()),
                String.valueOf(GeoConstants.CELL_TTL.toSeconds()),
                String.valueOf(LocationConstants.LAST_KNOWN_TTL.toSeconds()),
                String.valueOf(ping.receivedAtMs()));
    }

    /** The script this writer runs; exposed so tests can check its text. */
    RedisScript<Long> script() {
        return script;
    }
}
