package com.rider.locationservice.geo;

import com.uber.h3core.H3Core;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/**
 * Redis-backed {@link GeoIndex} using H3 cells instead of whole-degree
 * lat/lng bucketing or native Redis GEO commands. Cell membership is a plain
 * Redis Set — nearby search expands via H3's gridDisk (k-ring), which
 * correctly spans cell boundaries, unlike a single-key GEORADIUS call.
 *
 * <p>Writes happen in the per-ping script ({@code RedisDriverPingWriter}); this class only reads and removes.
 */
@Component
@RequiredArgsConstructor
public class RedisH3GeoIndex implements GeoIndex {

    private final StringRedisTemplate redisTemplate;
    private final H3Core h3Core;
    private final GeoIndexProperties properties;

    @Override
    public void removeDriver(String driverId) {
        String pointerKey = DriverRedisKeys.H3_DRIVER_CELL_PREFIX + driverId;
        String cellKey = redisTemplate.opsForValue().get(pointerKey);
        if (cellKey != null) {
            redisTemplate.opsForSet().remove(cellKey, driverId);
            redisTemplate.delete(pointerKey);
        }
    }

    /**
     * One SUNION over every cell of the k-ring instead of one SMEMBERS per cell (127, 331 or 1027 cells for a 5, 10
     * or 20 km search at resolution 7).
     */
    @Override
    public List<String> findNearbyDriverIds(double lat, double lng, double radiusKm) {
        int resolution = properties.getH3Resolution();
        List<String> cellKeys = H3CellKeys.diskKeys(h3Core, resolution, lat, lng,
                H3CellKeys.ringSizeFor(radiusKm, resolution));
        Set<String> driverIds = redisTemplate.opsForSet().union(cellKeys);
        return driverIds == null ? List.of() : List.copyOf(driverIds);
    }
}
