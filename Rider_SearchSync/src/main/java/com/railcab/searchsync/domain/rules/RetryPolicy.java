package com.railcab.searchsync.domain.rules;

import java.time.Duration;
import java.util.Set;
import java.util.function.DoubleSupplier;

/**
 * When and how long to wait before retrying a failed Elasticsearch call. Pure: the random source is injected so tests
 * are deterministic.
 */
public final class RetryPolicy {

    /** Request-level statuses worth retrying: too many requests and the gateway/availability family. */
    private static final Set<Integer> TRANSIENT_STATUSES = Set.of(429, 502, 503, 504);
    /** Item-level statuses worth retrying (only those items are re-sent). */
    private static final Set<Integer> RETRYABLE_ITEM_STATUSES = Set.of(429, 503);

    private final int limit;
    private final Duration initial;
    private final Duration max;
    private final DoubleSupplier random;

    public RetryPolicy(int limit, Duration initial, Duration max, DoubleSupplier random) {
        this.limit = limit;
        this.initial = initial;
        this.max = max;
        this.random = random;
    }

    /** Whether another retry is allowed after {@code retriesDone} retries. */
    public boolean canRetry(int retriesDone) {
        return retriesDone < limit;
    }

    /**
     * The delay before retry number {@code retriesDone + 1}: {@code initial * 2^retriesDone}, capped at the maximum,
     * with jitter between half and the whole of that value.
     */
    public Duration delay(int retriesDone) {
        long capNanos = max.toNanos();
        long base = initial.toNanos();
        for (int i = 0; i < retriesDone && base < capNanos; i++) {
            base = base > Long.MAX_VALUE / 2 ? Long.MAX_VALUE : base * 2;
        }
        base = Math.min(base, capNanos);
        double jitter = 0.5 + 0.5 * random.getAsDouble();
        return Duration.ofNanos((long) (base * jitter));
    }

    /** Whether a request-level HTTP status is transient. */
    public static boolean isTransientStatus(int status) {
        return TRANSIENT_STATUSES.contains(status);
    }

    /** Whether an item-level HTTP status should be retried. */
    public static boolean isRetryableItemStatus(int status) {
        return RETRYABLE_ITEM_STATUSES.contains(status);
    }
}
