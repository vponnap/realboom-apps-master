package com.railcab.train.admin.dashboard.rollup;

/** Fixed values of the dashboard rollup. Per-deployment values (interval, switch) are properties, not constants. */
public final class RollupConstants {

    /** Name of the lease that lets one instance at a time rebuild the daily numbers. */
    public static final String LOCK_NAME = "train-dashboard-rollup";

    /** How many days the chart can ask for at most (the 90d period), and so how far back the rollup keeps numbers. */
    public static final int ROLLUP_DAYS = 90;

    /** How many of the latest days each regular run recomputes; older days do not change (a booking's day is fixed when it is created). */
    public static final int RECENT_DAYS = 3;

    /** The tenant key of bookings that belong to no organization (stored before organizations existed). */
    public static final String SHARED_TENANT = "";

    /** The lease lasts a little longer than the interval, so a slow run is not started again on another instance. */
    public static final long LOCK_MARGIN_MS = 60_000L;

    private RollupConstants() {
    }
}
