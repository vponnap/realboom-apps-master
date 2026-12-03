package com.railcab.searchsync.application.sync;

import com.railcab.searchsync.domain.job.Tuning;
import com.railcab.searchsync.domain.rules.RetryPolicy;
import java.util.concurrent.ThreadLocalRandom;

/** Builds the retry policy of a job from its tuning. */
public final class Retries {

    private Retries() {
    }

    /** The production policy: the job's limit and backoff, with real randomness. */
    public static RetryPolicy of(Tuning tuning) {
        return new RetryPolicy(tuning.retryLimit(), tuning.backoffInitial(), tuning.backoffMax(),
                () -> ThreadLocalRandom.current().nextDouble());
    }
}
