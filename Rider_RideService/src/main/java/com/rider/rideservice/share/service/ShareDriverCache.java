package com.rider.rideservice.share.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.rideservice.client.dto.DriverSummary;
import com.rider.rideservice.service.RideService;
import com.rider.rideservice.share.ShareLinkConstants;
import com.rider.rideservice.share.dto.ShareDriverInfo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Driver display info for the public tracking page, from Dispatch (the existing {@code DispatchServiceClient} lookup)
 * and cached in Redis for {@link ShareLinkConstants#DRIVER_CACHE_TTL}, so a page polling every few seconds does not call
 * Dispatch each time. A Dispatch or Redis failure only means "not shown".
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ShareDriverCache {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final RideService rideService;

    public Optional<ShareDriverInfo> find(String driverId, String tenantId) {
        if (driverId == null) {
            return Optional.empty();
        }
        String key = ShareLinkConstants.DRIVER_CACHE_KEY_PREFIX
                + (tenantId != null ? tenantId : ShareLinkConstants.DRIVER_CACHE_NO_TENANT) + ":" + driverId;
        Optional<ShareDriverInfo> cached = read(key);
        if (cached.isPresent()) {
            return cached;
        }
        DriverSummary summary = rideService.lookupDriverSummary(driverId);
        if (summary == null) {
            return Optional.empty();
        }
        ShareDriverInfo info = ShareDriverInfo.from(summary);
        write(key, info);
        return Optional.of(info);
    }

    private Optional<ShareDriverInfo> read(String key) {
        try {
            String json = redisTemplate.opsForValue().get(key);
            return json == null ? Optional.empty() : Optional.of(objectMapper.readValue(json, ShareDriverInfo.class));
        } catch (JsonProcessingException | RuntimeException e) {
            log.warn("Could not read the cached share driver info {}: {}", key, e.getMessage());
            return Optional.empty();
        }
    }

    private void write(String key, ShareDriverInfo info) {
        try {
            redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(info), ShareLinkConstants.DRIVER_CACHE_TTL);
        } catch (JsonProcessingException | RuntimeException e) {
            log.warn("Could not cache the share driver info {}: {}", key, e.getMessage());
        }
    }
}
