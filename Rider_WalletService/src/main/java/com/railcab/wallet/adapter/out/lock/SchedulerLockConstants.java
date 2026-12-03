package com.railcab.wallet.adapter.out.lock;

/** SQL of {@link JdbcSchedulerLock}. */
final class SchedulerLockConstants {

    private SchedulerLockConstants() {
    }

    /** Atomic take-or-renew of a lease (database clock). Parameters: name, holder, lease milliseconds. */
    static final String ACQUIRE_SQL = "INSERT INTO scheduler_lock (name, holder, locked_until) "
            + "VALUES (?, ?, now() + (? * interval '1 millisecond')) "
            + "ON CONFLICT (name) DO UPDATE SET holder = EXCLUDED.holder, locked_until = EXCLUDED.locked_until "
            + "WHERE scheduler_lock.locked_until < now() OR scheduler_lock.holder = EXCLUDED.holder";

    /** Gives a lease back early. Parameters: name, holder. */
    static final String RELEASE_SQL = "UPDATE scheduler_lock SET locked_until = now() - interval '1 second' "
            + "WHERE name = ? AND holder = ?";

    /** Holder prefix when the host name can not be read. */
    static final String FALLBACK_HOST = "instance";
}
