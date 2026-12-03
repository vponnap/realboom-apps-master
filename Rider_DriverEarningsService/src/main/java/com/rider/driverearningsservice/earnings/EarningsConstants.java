package com.rider.driverearningsservice.earnings;

/** Fixed values of the live earnings feature (display limits only; money scale and rounding stay in EarningsCalculator). */
public final class EarningsConstants {

    private EarningsConstants() {
    }

    /** Most recent completed rides returned by the payments list. */
    public static final int RECENT_PAYMENTS_LIMIT = 100;
    /** Converts Rider_DispatchService's 0..1 acceptance rate to a percentage. */
    public static final int ACCEPTANCE_RATE_PERCENT_FACTOR = 100;
}
