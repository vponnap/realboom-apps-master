package com.railcab.reports.configuration.security;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

@Service
public class RateLimitService {

    private final StringRedisTemplate redisTemplate;

    public RateLimitService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public record RateLimitDecision(boolean allowed, long limit, long remaining, long retryAfterSeconds) {}

    public RateLimitDecision evaluate(String key, int limit, int windowSeconds) {
        int safeLimit = Math.max(1, limit);
        int safeWindowSeconds = Math.max(1, windowSeconds);

        Long count = redisTemplate.opsForValue().increment(key);
        if (count == null) {
            return new RateLimitDecision(false, safeLimit, 0L, safeWindowSeconds);
        }

        if (count == 1L) {
            redisTemplate.expire(key, Duration.ofSeconds(safeWindowSeconds));
        }

        long remaining = Math.max(0L, safeLimit - count);
        long ttlSeconds = redisTemplate.getExpire(key, TimeUnit.SECONDS);
        if (ttlSeconds < 0L) {
            ttlSeconds = safeWindowSeconds;
        }

        return new RateLimitDecision(count <= safeLimit, safeLimit, remaining, ttlSeconds);
    }

    public boolean isAllowed(String key, int limit, int windowSeconds) {
        return evaluate(key, limit, windowSeconds).allowed();
    }
}
