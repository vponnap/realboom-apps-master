package com.rider.dispatchservice.dispatch.model;

/** Lifecycle of the multi-round driver search for one ride. */
public enum DispatchSearchStatus {
    /** Offers are being made, or the next round is pending. */
    ACTIVE,
    /** A driver accepted; no further offers are made. */
    ASSIGNED,
    /** Every round or the overall deadline was used up without an acceptance ("no driver found"). */
    EXHAUSTED,
    /** The ride left SEARCHING (cancelled, expired by the Ride service, ...) while the search was active. */
    CANCELLED
}
