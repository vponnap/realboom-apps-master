package com.rider.rideservice.service;

/**
 * A ride's fare split cannot be decided now, so the ride is not settled and nobody invents a fee. It is an
 * {@link IllegalStateException} so the wallet settlement and the background split job keep treating it as "try again later"
 * (with their existing backoff). {@link #reason()} says why.
 */
public class RideSplitUnavailableException extends IllegalStateException {

    /** Why the split is unavailable. */
    public enum Reason {
        /** The ride has no organization: no plan can ever apply, so it needs an operator's attention (logged as an alert). */
        NO_ORGANIZATION,
        /** The ride's organization has no commission plan in force for it yet. */
        NO_PLAN,
        /** The plan in force gives the driver a negative share or more than the fare. */
        IMPOSSIBLE_SHARE
    }

    private final Reason reason;

    public RideSplitUnavailableException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
