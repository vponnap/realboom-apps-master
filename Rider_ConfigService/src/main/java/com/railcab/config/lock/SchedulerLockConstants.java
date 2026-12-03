package com.railcab.config.lock;

/** SQL used by {@link SchedulerLock}. */
final class SchedulerLockConstants {

    private SchedulerLockConstants() {
    }

    /**
     * Atomic take-or-renew of a lease. The row is inserted when absent; when present it is overwritten only
     * if the previous lease has run out or is already ours, so exactly one caller gets an update count of 1.
     * Both timestamps come from the database clock, so instances with skewed clocks agree on expiry.
     * Parameters: name, holder, lease milliseconds.
     */
    static final String ACQUIRE_SQL = "INSERT INTO scheduler_locks (name, holder, locked_until) "
            + "VALUES (?, ?, now() + (? * interval '1 millisecond')) "
            + "ON CONFLICT (name) DO UPDATE SET holder = EXCLUDED.holder, locked_until = EXCLUDED.locked_until "
            + "WHERE scheduler_locks.locked_until < now() OR scheduler_locks.holder = EXCLUDED.holder";

    /** Gives a lease back early. Parameters: name, holder. */
    static final String RELEASE_SQL = "UPDATE scheduler_locks SET locked_until = now() - interval '1 second' "
            + "WHERE name = ? AND holder = ?";

    /** Holder id used when the host name can not be resolved. */
    static final String FALLBACK_HOLDER = "instance";
}
