package com.railcab.config.setting.repository;

/**
 * Persistence port for the single-row global change counter. Both calls must run inside the caller's
 * transaction: {@link #next()} takes the row lock and keeps it until that transaction ends, so versions are
 * handed out one at a time and version order equals commit order.
 */
public interface ConfigVersionCounterRepository {

    /** Atomically increments the counter and returns the new value. */
    long next();

    /** The current value (0 before the first change). */
    long current();
}
