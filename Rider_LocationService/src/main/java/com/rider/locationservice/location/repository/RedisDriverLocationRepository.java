package com.rider.locationservice.location.repository;

import com.rider.locationservice.geo.DriverRedisKeys;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.RedisOperations;
import org.springframework.data.redis.core.SessionCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Redis-backed {@link DriverLocationRepository} — the {@code driver:loc:*} last-known-position hash. */
@Repository
@RequiredArgsConstructor
public class RedisDriverLocationRepository implements DriverLocationRepository {

    /** Hash fields read for a position, in the order {@link #toStoredLocation} expects them. */
    private static final List<Object> POSITION_FIELDS = List.of(DriverRedisKeys.FIELD_LAT, DriverRedisKeys.FIELD_LNG,
            DriverRedisKeys.FIELD_TIMESTAMP_MS, DriverRedisKeys.LOC_TENANT_FIELD);

    private final StringRedisTemplate redisTemplate;

    @Override
    public Optional<StoredLocation> findByDriverId(String driverId) {
        Map<Object, Object> entries = redisTemplate.opsForHash().entries(DriverRedisKeys.LOC_HASH_PREFIX + driverId);
        if (entries.isEmpty()) {
            return Optional.empty();
        }
        return toStoredLocation(entries.get(DriverRedisKeys.FIELD_LAT), entries.get(DriverRedisKeys.FIELD_LNG),
                entries.get(DriverRedisKeys.FIELD_TIMESTAMP_MS), entries.get(DriverRedisKeys.LOC_TENANT_FIELD));
    }

    /** One pipelined HMGET per driver, sent in a single round trip instead of one HGETALL round trip each. */
    @Override
    public Map<String, StoredLocation> findByDriverIds(Collection<String> driverIds) {
        if (driverIds == null || driverIds.isEmpty()) {
            return Map.of();
        }
        List<String> ids = new ArrayList<>(driverIds);
        List<Object> replies = redisTemplate.executePipelined(new SessionCallback<Object>() {
            @Override
            @SuppressWarnings({"unchecked", "rawtypes"})
            public Object execute(RedisOperations operations) throws DataAccessException {
                for (String id : ids) {
                    operations.opsForHash().multiGet(DriverRedisKeys.LOC_HASH_PREFIX + id, POSITION_FIELDS);
                }
                return null;
            }
        });
        Map<String, StoredLocation> found = new HashMap<>();
        for (int i = 0; i < ids.size() && i < replies.size(); i++) {
            String id = ids.get(i);
            if (replies.get(i) instanceof List<?> values && values.size() == POSITION_FIELDS.size()) {
                toStoredLocation(values.get(0), values.get(1), values.get(2), values.get(3))
                        .ifPresent(location -> found.put(id, location));
            }
        }
        return found;
    }

    @Override
    public void delete(String driverId) {
        redisTemplate.delete(DriverRedisKeys.LOC_HASH_PREFIX + driverId);
    }

    private static Optional<StoredLocation> toStoredLocation(Object lat, Object lng, Object timestampMs, Object tenant) {
        if (lat == null || lng == null) {
            return Optional.empty();
        }
        long timestamp = timestampMs != null ? Long.parseLong(timestampMs.toString()) : 0L;
        String tenantId = tenant == null || tenant.toString().isBlank() ? null : tenant.toString();
        return Optional.of(new StoredLocation(Double.parseDouble(lat.toString()), Double.parseDouble(lng.toString()),
                timestamp, tenantId));
    }
}
