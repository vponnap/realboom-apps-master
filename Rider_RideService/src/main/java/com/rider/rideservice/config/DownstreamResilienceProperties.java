package com.rider.rideservice.config;

import com.railcab.resilient.ResilienceProfile;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Per-downstream resilience limits ({@code rider.downstream.<pricing|location|dispatch|customer|wallet|uam|franchise|payment>.*}). Each downstream
 * gets its own timeout, retry, bulkhead and circuit breaker so one slow service cannot starve the
 * others. Defaults keep retries inside a ride request's budget.
 */
@Data
@Component
@ConfigurationProperties(prefix = "rider.downstream")
public class DownstreamResilienceProperties {

    private Downstream pricing = new Downstream(3000, 2, 25, 20, 10, 50f, 15000);
    private Downstream location = new Downstream(3000, 2, 25, 20, 10, 50f, 15000);
    private Downstream dispatch = new Downstream(3000, 2, 25, 20, 10, 50f, 15000);
    private Downstream customer = new Downstream(3000, 2, 25, 20, 10, 50f, 15000);
    private Downstream wallet = new Downstream(3000, 3, 25, 20, 10, 50f, 15000);
    /** UAM's operating-model lookup at booking (cached per organization, see {@code rider.operator.*}). */
    private Downstream uam = new Downstream(2000, 2, 25, 20, 10, 50f, 15000);
    /** Rider_FranchiseService's covering-franchise lookup at booking of a FRANCHISE organization. */
    private Downstream franchise = new Downstream(2000, 2, 25, 20, 10, 50f, 15000);
    /** Rider_PaymentService's direct-collection record (a background job, idempotent on the ride). */
    private Downstream payment = new Downstream(3000, 2, 10, 20, 10, 50f, 15000);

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
