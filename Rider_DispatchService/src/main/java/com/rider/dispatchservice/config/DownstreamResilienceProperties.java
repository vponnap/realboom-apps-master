package com.rider.dispatchservice.config;

import com.railcab.resilient.ResilienceProfile;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Per-downstream resilience limits ({@code rider.downstream.<ride|location|dms|pricing>.*}). Each downstream
 * gets its own timeout, retry, bulkhead and circuit breaker so one slow service cannot starve the
 * others. Defaults are tuned for the dispatch hot path: retries stay well inside a request's budget.
 */
@Data
@Component
@ConfigurationProperties(prefix = "rider.downstream")
public class DownstreamResilienceProperties {

    private Downstream ride = new Downstream(3000, 3, 25, 20, 10, 50f, 15000);
    private Downstream location = new Downstream(3000, 2, 25, 20, 10, 50f, 15000);
    private Downstream dms = new Downstream(10000, 2, 10, 20, 10, 50f, 15000);
    /** Geo zones for the airport queue: short timeout, an outage only drops the queue ordering. */
    private Downstream pricing = new Downstream(2000, 2, 25, 20, 10, 50f, 15000);
    /** Subscription status before a driver goes online: short timeout, an outage falls back to the last known answer. */
    private Downstream franchise = new Downstream(2000, 2, 25, 20, 10, 50f, 15000);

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
