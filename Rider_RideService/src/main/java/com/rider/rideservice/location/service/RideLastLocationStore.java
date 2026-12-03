package com.rider.rideservice.location.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.rideservice.location.LastLocationConstants;
import com.rider.rideservice.location.dto.RideLastLocation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * The last relayed driver position of a ride, kept in this service's Redis ({@code ride:lastloc:{rideId}}, 120 s) for
 * the public trip-tracking page, so a page poll never has to call Location. Best-effort both ways: a Redis failure only
 * logs (the relay itself must never fail because of it) and a read failure means "not known".
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class RideLastLocationStore {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public void save(String rideId, RideLastLocation location) {
        try {
            redisTemplate.opsForValue().set(LastLocationConstants.KEY_PREFIX + rideId,
                    objectMapper.writeValueAsString(location), LastLocationConstants.TTL);
        } catch (JsonProcessingException | RuntimeException e) {
            log.warn("Could not store the last location of ride {}: {}", rideId, e.getMessage());
        }
    }

    /**
     * The ride's last position, only when it was sent by {@code driverId} (the ride's current driver): after a
     * reassignment the previous driver's last ping is not where the car is. Empty for no driver, too.
     */
    public Optional<RideLastLocation> find(String rideId, String driverId) {
        if (driverId == null) {
            return Optional.empty();
        }
        try {
            String json = redisTemplate.opsForValue().get(LastLocationConstants.KEY_PREFIX + rideId);
            return json == null ? Optional.empty() : Optional.of(objectMapper.readValue(json, RideLastLocation.class))
                    .filter(location -> driverId.equals(location.driverId()));
        } catch (JsonProcessingException | RuntimeException e) {
            log.warn("Could not read the last location of ride {}: {}", rideId, e.getMessage());
            return Optional.empty();
        }
    }
}
