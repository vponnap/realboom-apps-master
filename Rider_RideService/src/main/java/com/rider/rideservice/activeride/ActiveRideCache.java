package com.rider.rideservice.activeride;

import com.rider.rideservice.model.RideStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Redis cache, shared by every Ride instance, of (a) a ride's access snapshot, read by the location relay on every
 * driver ping, and (b) a driver's active ride id, or the fact that there is none, read by the driver-active endpoint.
 * Entries live for {@code rider.ride.active-cache.ttl} (default 8 s) and are deleted on every lifecycle change of the
 * ride (see {@link ActiveRideCacheEvictionListener}). Fails open: a Redis error is logged and the caller reads the
 * database as if nothing were cached.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ActiveRideCache {

    private final StringRedisTemplate redisTemplate;
    private final ActiveRideCacheProperties properties;
    private final Clock clock;

    /** A driver's cached answer: the active ride's id, or null for "no active ride". */
    public record CachedActiveRide(String rideId) {
    }

    public Optional<RideAccessSnapshot> findRide(String rideId) {
        if (!properties.isEnabled()) {
            return Optional.empty();
        }
        try {
            String value = redisTemplate.opsForValue().get(ActiveRideConstants.RIDE_ACCESS_KEY_PREFIX + rideId);
            return value == null ? Optional.empty() : decodeRide(rideId, value);
        } catch (RuntimeException e) {
            log.warn("Active-ride cache read failed for ride {}, reading the database: {}", rideId, e.getMessage());
            return Optional.empty();
        }
    }

    public void putRide(RideAccessSnapshot ride) {
        if (!properties.isEnabled()) {
            return;
        }
        try {
            redisTemplate.opsForValue().set(ActiveRideConstants.RIDE_ACCESS_KEY_PREFIX + ride.rideId(),
                    encodeRide(ride), properties.getTtl());
        } catch (RuntimeException e) {
            log.warn("Active-ride cache write failed for ride {}: {}", ride.rideId(), e.getMessage());
        }
    }

    /** The driver's cached active ride for this caller scope; empty when nothing (still valid) is cached. */
    public Optional<CachedActiveRide> findDriverActiveRide(String driverId, String scopeKey) {
        if (!properties.isEnabled()) {
            return Optional.empty();
        }
        try {
            Object value = redisTemplate.opsForHash().get(ActiveRideConstants.DRIVER_ACTIVE_KEY_PREFIX + driverId, scopeKey);
            return value == null ? Optional.empty() : decodeDriverEntry(value.toString());
        } catch (RuntimeException e) {
            log.warn("Active-ride cache read failed for driver {}, reading the database: {}", driverId, e.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Caches the driver's active ride (null for none). Each scope field carries its own expiry time, so one field
     * written later does not keep another alive past its lifetime.
     */
    public void putDriverActiveRide(String driverId, String scopeKey, String rideId) {
        if (!properties.isEnabled()) {
            return;
        }
        String key = ActiveRideConstants.DRIVER_ACTIVE_KEY_PREFIX + driverId;
        long expiresAt = clock.millis() + properties.getTtl().toMillis();
        try {
            redisTemplate.opsForHash().put(key, scopeKey,
                    expiresAt + ActiveRideConstants.VALUE_SEPARATOR + (rideId == null ? "" : rideId));
            redisTemplate.expire(key, properties.getTtl());
        } catch (RuntimeException e) {
            log.warn("Active-ride cache write failed for driver {}: {}", driverId, e.getMessage());
        }
    }

    /** Deletes the ride's snapshot and the active-ride entries of the given drivers, in one command. */
    public void evict(String rideId, Collection<String> driverIds) {
        List<String> keys = new ArrayList<>();
        if (rideId != null && !rideId.isBlank()) {
            keys.add(ActiveRideConstants.RIDE_ACCESS_KEY_PREFIX + rideId);
        }
        driverIds.stream().filter(Objects::nonNull).filter(id -> !id.isBlank()).distinct()
                .forEach(id -> keys.add(ActiveRideConstants.DRIVER_ACTIVE_KEY_PREFIX + id));
        if (keys.isEmpty()) {
            return;
        }
        try {
            redisTemplate.delete(keys);
        } catch (RuntimeException e) {
            log.warn("Active-ride cache eviction failed for ride {} (entries expire on their own): {}", rideId, e.getMessage());
        }
    }

    /**
     * {@code status|customerId|driverId|tenantId|pickupLat|pickupLng|cityCode|nearbyNotified}. An entry in the older
     * four-field form is not decoded (read from the database instead) and is gone within one TTL.
     */
    private static String encodeRide(RideAccessSnapshot ride) {
        return String.join(ActiveRideConstants.VALUE_SEPARATOR,
                ride.status() == null ? "" : ride.status().name(),
                nullToEmpty(ride.customerId()), nullToEmpty(ride.driverId()), nullToEmpty(ride.tenantId()),
                ride.pickupLat() == null ? "" : ride.pickupLat().toString(),
                ride.pickupLng() == null ? "" : ride.pickupLng().toString(),
                nullToEmpty(ride.cityCode()), Boolean.toString(ride.driverNearbyNotified()));
    }

    private static Optional<RideAccessSnapshot> decodeRide(String rideId, String value) {
        String[] parts = value.split(ActiveRideConstants.VALUE_SEPARATOR_REGEX, -1);
        if (parts.length != ActiveRideConstants.RIDE_ACCESS_FIELDS) {
            return Optional.empty();
        }
        try {
            RideStatus status = parts[0].isEmpty() ? null : RideStatus.valueOf(parts[0]);
            return Optional.of(new RideAccessSnapshot(rideId, status, emptyToNull(parts[1]), emptyToNull(parts[2]),
                    emptyToNull(parts[3]), parseDouble(parts[4]), parseDouble(parts[5]), emptyToNull(parts[6]),
                    Boolean.parseBoolean(parts[7])));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    /** Null for an empty field; a malformed number throws (NumberFormatException is an IllegalArgumentException). */
    private static Double parseDouble(String value) {
        return value == null || value.isEmpty() ? null : Double.valueOf(value);
    }

    private Optional<CachedActiveRide> decodeDriverEntry(String value) {
        String[] parts = value.split(ActiveRideConstants.VALUE_SEPARATOR_REGEX, -1);
        if (parts.length != 2) {
            return Optional.empty();
        }
        try {
            if (Long.parseLong(parts[0]) <= clock.millis()) {
                return Optional.empty();
            }
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
        return Optional.of(new CachedActiveRide(emptyToNull(parts[1])));
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static String emptyToNull(String value) {
        return value == null || value.isEmpty() ? null : value;
    }
}
