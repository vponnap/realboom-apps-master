package com.rider.dispatchservice.driver.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.dispatchservice.driver.DriverConstants;
import com.rider.dispatchservice.driver.model.DriverEntity;
import com.rider.dispatchservice.driver.model.DriverStatus;
import com.rider.dispatchservice.driver.repository.DriverRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * This service's own Redis-backed cache of driver status/profile, adapted from the
 * monolith's driver.service.DriverCacheService (which cached the whole Mongo Driver
 * document via Spring's @Cacheable). Here it is implemented directly against
 * StringRedisTemplate (JSON-serialized DriverEntity) so the fast-path used by dispatch
 * matching (findById + the AVAILABLE marker key) doesn't round-trip Postgres on every
 * lookup during a dispatch round.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DriverCacheService {

    public static final String AVAILABLE_KEY_PREFIX = DriverConstants.AVAILABLE_KEY_PREFIX;

    private final DriverRepository driverRepository;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public Optional<DriverEntity> findById(String driverId) {
        String key = DriverConstants.DRIVER_CACHE_KEY_PREFIX + driverId;
        return parse(driverId, redisTemplate.opsForValue().get(key)).or(() -> loadFromDatabase(driverId));
    }

    /**
     * {@link #findById} for many drivers at one Redis round trip. A driver that is not cached, or whose cached copy
     * cannot be read, falls back to the database as there. A driver found nowhere is absent from the result.
     */
    public Map<String, DriverEntity> findAllById(List<String> driverIds) {
        Map<String, DriverEntity> found = new HashMap<>();
        if (driverIds.isEmpty()) {
            return found;
        }
        List<String> cached = redisTemplate.opsForValue().multiGet(
                driverIds.stream().map(id -> DriverConstants.DRIVER_CACHE_KEY_PREFIX + id).toList());
        for (int i = 0; i < driverIds.size(); i++) {
            String driverId = driverIds.get(i);
            parse(driverId, cached == null ? null : cached.get(i)).or(() -> loadFromDatabase(driverId))
                    .ifPresent(driver -> found.put(driverId, driver));
        }
        return found;
    }

    private Optional<DriverEntity> parse(String driverId, String cached) {
        if (cached == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(objectMapper.readValue(cached, DriverEntity.class));
        } catch (Exception e) {
            log.warn("Failed to deserialize cached driver {}, falling back to DB: {}", driverId, e.getMessage());
            return Optional.empty();
        }
    }

    private Optional<DriverEntity> loadFromDatabase(String driverId) {
        Optional<DriverEntity> fromDb = driverRepository.findById(driverId);
        fromDb.ifPresent(this::put);
        return fromDb;
    }

    public void put(DriverEntity driver) {
        try {
            String json = objectMapper.writeValueAsString(driver);
            redisTemplate.opsForValue().set(DriverConstants.DRIVER_CACHE_KEY_PREFIX + driver.getId(), json, DriverConstants.DRIVER_CACHE_TTL);
        } catch (Exception e) {
            log.warn("Failed to cache driver {}: {}", driver.getId(), e.getMessage());
        }
        syncAvailabilityMarker(driver);
    }

    public void evict(String driverId) {
        redisTemplate.delete(DriverConstants.DRIVER_CACHE_KEY_PREFIX + driverId);
        redisTemplate.delete(AVAILABLE_KEY_PREFIX + driverId);
    }

    /**
     * Maintains a lightweight "is this driver AVAILABLE" marker key, independent of the
     * full cached profile, so dispatch search can do a cheap EXISTS check per candidate
     * (mirrors the monolith's DriverRedisKeys.ONLINE_KEY_PREFIX pattern) without
     * deserializing the whole driver JSON just to read one enum field.
     */
    private void syncAvailabilityMarker(DriverEntity driver) {
        String markerKey = AVAILABLE_KEY_PREFIX + driver.getId();
        if (driver.getStatus() == DriverStatus.AVAILABLE) {
            redisTemplate.opsForValue().set(markerKey, DriverConstants.AVAILABLE_MARKER_VALUE, DriverConstants.AVAILABLE_MARKER_TTL);
        } else {
            redisTemplate.delete(markerKey);
        }
    }

    public boolean isAvailable(String driverId) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(AVAILABLE_KEY_PREFIX + driverId));
    }

    /** The drivers of {@code driverIds} that {@link #isAvailable} holds for, at one Redis round trip. */
    public Set<String> findAvailable(List<String> driverIds) {
        Set<String> available = new HashSet<>();
        if (driverIds.isEmpty()) {
            return available;
        }
        List<String> markers = redisTemplate.opsForValue().multiGet(
                driverIds.stream().map(id -> AVAILABLE_KEY_PREFIX + id).toList());
        for (int i = 0; markers != null && i < driverIds.size(); i++) {
            if (markers.get(i) != null) {
                available.add(driverIds.get(i));
            }
        }
        return available;
    }
}
