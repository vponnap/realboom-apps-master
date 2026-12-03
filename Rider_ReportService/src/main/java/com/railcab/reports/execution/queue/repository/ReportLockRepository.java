package com.railcab.reports.execution.queue.repository;

import java.time.Duration;

/**
 * Store-agnostic port of the short-lived distributed lock that keeps one report run (or retry) from executing twice. A
 * lock is a unique key with an expiry: acquiring succeeds for exactly one caller while the key is free or its previous
 * holder's lease has expired.
 */
public interface ReportLockRepository {

    /**
     * Tries to take the lock {@code key} for {@code ttl}.
     *
     * @return true when this caller now holds it, false when somebody else does
     */
    boolean tryAcquire(String key, Duration ttl);

    /** Releases the lock {@code key}; releasing a lock that is not held is a no-op. */
    void release(String key);
}
