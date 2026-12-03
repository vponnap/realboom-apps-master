package com.railcab.wallet.domain.port;

/**
 * A named lease so a periodic job runs on ONE instance at a time when the service is scaled out. An instance
 * takes the lease for a while; the others find it taken and skip that round. If the holder dies the lease runs
 * out and another instance takes over, so nothing needs cleaning up.
 */
public interface SchedulerLock {

    /**
     * @param name      lease name, e.g. {@code wallet-reconciliation}
     * @param ttlMillis how long the lease lasts if it is not released first; must be positive
     * @return true when this instance now holds the lease; a database problem counts as "not taken"
     */
    boolean tryAcquire(String name, long ttlMillis);

    /** Gives the lease back early. Only the current holder can release. */
    void release(String name);
}
