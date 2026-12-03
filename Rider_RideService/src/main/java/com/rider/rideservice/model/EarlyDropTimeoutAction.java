package com.rider.rideservice.model;

import java.util.Locale;

/** What an early-drop request the customer did not answer in time turns into ({@code ride.earlyDrop.timeoutAction}). */
public enum EarlyDropTimeoutAction {
    /** End the ride at the estimated fare, as if the customer accepted. */
    ACCEPT,
    /** Keep the trip going, as if the customer declined. */
    REJECT,
    /**
     * End the ride at the chargeable fare and open a dispute ({@code EARLY_DROP_TIMEOUT}) that operations resolve; a
     * wallet ride is not settled until then.
     */
    ESCALATE;

    /** The catalogue default. */
    public static final EarlyDropTimeoutAction DEFAULT = ESCALATE;

    /** Reads a configured value; blank or unknown values fall back to {@link #DEFAULT}. */
    public static EarlyDropTimeoutAction parse(String value) {
        if (value == null || value.isBlank()) {
            return DEFAULT;
        }
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return DEFAULT;
        }
    }
}
