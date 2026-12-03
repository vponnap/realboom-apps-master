package com.rider.admin.ridedispute.domain;

/**
 * How ops settle a disputed early-drop ride (contract: docs/RIDE_FLOW_FIXES_2026-11.md section 5). The names are the
 * wire values RideService accepts.
 */
public enum DisputeResolution {
    /** Keep the chargeable fare the trip was completed at. */
    ACCEPT,
    /** Charge a fare ops set by hand ({@code finalFare} required). */
    ADJUST,
    /** Waive the fare (RideService sets it to 0 for a cash or wallet ride not yet settled). */
    REFUND;

    /** Whether this resolution needs an ops-entered final fare. */
    public boolean requiresFinalFare() {
        return this == ADJUST;
    }
}
