package com.railcab.franchise.config;

import java.time.Duration;

import org.springframework.boot.context.properties.bind.DefaultValue;

import com.railcab.resilient.ResilienceProfile;

/**
 * Timeouts, retries, bulkhead and circuit breaker of calls to one downstream service ({@code franchise.uam.resilience.*},
 * {@code franchise.nms.resilience.*}).
 */
public record ResilienceProperties(
        @DefaultValue("5000") long callTimeoutMs,
        @DefaultValue("3") int maxAttempts,
        @DefaultValue("10") int maxConcurrentCalls,
        @DefaultValue("20") int breakerWindowSize,
        @DefaultValue("10") int breakerMinimumCalls,
        @DefaultValue("50") float breakerFailureRatePercent,
        @DefaultValue("30000") long breakerOpenMs) {

    /** The profile the shared {@code ResilientCaller} is built from. */
    public ResilienceProfile toProfile() {
        return ResilienceProfile.defaults()
                .withCallTimeout(Duration.ofMillis(callTimeoutMs))
                .withMaxAttempts(maxAttempts)
                .withMaxConcurrentCalls(maxConcurrentCalls)
                .withBreaker(breakerWindowSize, breakerMinimumCalls, breakerFailureRatePercent, Duration.ofMillis(breakerOpenMs));
    }
}
