package com.rider.locationservice.shared.config;

import com.railcab.resilient.ResilienceProfile;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Resilience limits for outbound service calls ({@code rider.downstream.dispatch.*}): timeout, retry,
 * bulkhead and circuit breaker. The maps-provider calls keep their own Resilience4j configuration.
 */
@Data
@Component
@ConfigurationProperties(prefix = "rider.downstream")
public class DownstreamResilienceProperties {

    private Downstream dispatch = new Downstream(3000, 2, 10, 20, 10, 50f, 15000);

    /** Limits for one downstream; {@link #toProfile()} turns them into the shared library's profile. */
    @Data
    public static class Downstream {
        private long callTimeoutMs;
        private int maxAttempts;
        private int maxConcurrentCalls;
        private int breakerWindowSize;
        private int breakerMinimumCalls;
        private float breakerFailureRatePercent;
        private long breakerOpenMs;

        public Downstream() {
        }

        public Downstream(long callTimeoutMs, int maxAttempts, int maxConcurrentCalls, int breakerWindowSize,
                          int breakerMinimumCalls, float breakerFailureRatePercent, long breakerOpenMs) {
            this.callTimeoutMs = callTimeoutMs;
            this.maxAttempts = maxAttempts;
            this.maxConcurrentCalls = maxConcurrentCalls;
            this.breakerWindowSize = breakerWindowSize;
            this.breakerMinimumCalls = breakerMinimumCalls;
            this.breakerFailureRatePercent = breakerFailureRatePercent;
            this.breakerOpenMs = breakerOpenMs;
        }

        public ResilienceProfile toProfile() {
            return ResilienceProfile.defaults()
                    .withCallTimeout(Duration.ofMillis(callTimeoutMs))
                    .withMaxAttempts(maxAttempts)
                    .withMaxConcurrentCalls(maxConcurrentCalls)
                    .withBreaker(breakerWindowSize, breakerMinimumCalls, breakerFailureRatePercent,
                            Duration.ofMillis(breakerOpenMs));
        }
    }
}
