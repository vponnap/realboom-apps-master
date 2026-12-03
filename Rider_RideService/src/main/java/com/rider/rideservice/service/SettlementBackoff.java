package com.rider.rideservice.service;

import java.time.Duration;

/** How long a wallet ride waits before its next settlement try. */
final class SettlementBackoff {

    /** The delay stops doubling here; well past any sensible maximum, and it keeps the shift from overflowing. */
    private static final int MAX_DOUBLINGS = 20;

    private SettlementBackoff() {
    }

    /**
     * @param earlierFailures failed tries before the one that just failed
     * @return {@code base} doubled once per earlier failure, never more than {@code max}
     */
    static Duration delay(int earlierFailures, Duration base, Duration max) {
        Duration delay = base.multipliedBy(1L << Math.min(Math.max(earlierFailures, 0), MAX_DOUBLINGS));
        return delay.compareTo(max) > 0 ? max : delay;
    }
}
