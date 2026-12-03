package com.rider.rideservice.admin.trend;

import com.rider.rideservice.model.RideStatus;

import java.util.List;

/** Fixed values of the admin rides-trend feature. Per-deployment values (intervals, the on/off switch) are properties. */
public final class RideTrendConstants {

    /** Name of the ShedLock lease shared by every rollup run, so only one instance rebuilds at a time. */
    public static final String LOCK_NAME = "ride-daily-stats-rollup";

    /** How many days the trend can ask for at most, and so how far back the rollup keeps numbers. */
    public static final int MAX_DAYS = 90;

    /** How many days the trend shows when the caller does not say. */
    public static final int DEFAULT_DAYS = 30;

    /** How many of the latest days each regular run recomputes (today and yesterday: a ride can finish after midnight). */
    public static final int RECENT_DAYS = 2;

    /** The organization key of rides that belong to no organization (stored before organizations existed). */
    public static final String SHARED_TENANT = "";

    /** Statuses that count as a finished ride (same group as the admin ride list's completed filter). */
    public static final List<RideStatus> COMPLETED = List.of(RideStatus.RIDE_COMPLETED, RideStatus.PAYMENT_COMPLETED, RideStatus.CLOSED);

    /** Statuses that count as a ride that did not happen (same group as the admin ride list's cancelled filter). */
    public static final List<RideStatus> CANCELLED = List.of(RideStatus.CANCELLED, RideStatus.EXPIRED, RideStatus.NO_DRIVER);

    /** Scale of the revenue figure, rupees and paise. */
    public static final int REVENUE_SCALE = 2;

    private RideTrendConstants() {
    }
}
