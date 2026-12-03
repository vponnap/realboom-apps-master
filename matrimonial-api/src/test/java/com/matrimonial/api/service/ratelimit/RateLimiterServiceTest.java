package com.matrimonial.api.service.ratelimit;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimiterServiceTest {

    private final RateLimiterService rateLimiterService = new RateLimiterService();

    @Test
    void allowsConsumptionUpToCapacity() {
        String key = "test-key-1";

        assertThat(rateLimiterService.tryConsume(key, 3, Duration.ofMinutes(1))).isTrue();
        assertThat(rateLimiterService.tryConsume(key, 3, Duration.ofMinutes(1))).isTrue();
        assertThat(rateLimiterService.tryConsume(key, 3, Duration.ofMinutes(1))).isTrue();
    }

    @Test
    void rejectsConsumptionBeyondCapacity() {
        String key = "test-key-2";

        assertThat(rateLimiterService.tryConsume(key, 2, Duration.ofMinutes(1))).isTrue();
        assertThat(rateLimiterService.tryConsume(key, 2, Duration.ofMinutes(1))).isTrue();
        assertThat(rateLimiterService.tryConsume(key, 2, Duration.ofMinutes(1))).isFalse();
    }

    @Test
    void tracksDistinctKeysIndependently() {
        assertThat(rateLimiterService.tryConsume("key-a", 1, Duration.ofMinutes(1))).isTrue();
        assertThat(rateLimiterService.tryConsume("key-a", 1, Duration.ofMinutes(1))).isFalse();

        assertThat(rateLimiterService.tryConsume("key-b", 1, Duration.ofMinutes(1))).isTrue();
    }
}
