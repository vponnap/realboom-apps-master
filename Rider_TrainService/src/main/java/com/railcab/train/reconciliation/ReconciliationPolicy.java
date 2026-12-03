package com.railcab.train.reconciliation;

import java.time.Duration;
import java.time.OffsetDateTime;

/**
 * Retry schedule of the reconciliation job: the delay doubles after every attempt up to a cap, and after
 * {@code maxAttempts} the booking is handed to operations instead of being retried forever.
 *
 * @param baseDelay   delay after the first attempt
 * @param maxDelay    upper bound of the delay
 * @param maxAttempts attempts after which the booking goes to manual review
 */
public record ReconciliationPolicy(Duration baseDelay, Duration maxDelay, int maxAttempts) {

    /**
     * Time of the next check.
     *
     * @param attemptNumber the attempt that has just run (1 for the first)
     * @param now           current time
     * @return {@code now + baseDelay * 2^(attemptNumber-1)}, capped at {@code maxDelay}
     */
    public OffsetDateTime nextCheck(int attemptNumber, OffsetDateTime now) {
        int shift = Math.min(Math.max(attemptNumber - 1, 0), 20);
        Duration delay = baseDelay.multipliedBy(1L << shift);
        if (delay.compareTo(maxDelay) > 0 || delay.isNegative()) {
            delay = maxDelay;
        }
        return now.plus(delay);
    }

    /** True once the attempt that has just run was the last one allowed. */
    public boolean isExhausted(int attemptNumber) {
        return attemptNumber >= maxAttempts;
    }
}
