package com.rider.rideservice.service;

import java.time.Duration;

/** Fixed values of the per-ride distributed lock. */
public final class RideLockConstants {

    public static final String LOCK_PREFIX = "ride:lock:";
    public static final Duration LOCK_TTL = Duration.ofSeconds(10);
    /** The lock is renewed three times per TTL while held. */
    public static final Duration RENEWAL_INTERVAL = LOCK_TTL.dividedBy(3);
    public static final String RENEWAL_THREAD_NAME = "ride-lock-renewal";

    private RideLockConstants() {
    }
}
