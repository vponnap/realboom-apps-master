package com.rider.driverearningsservice.incentive;

import java.math.BigDecimal;

/**
 * Fixed values of the weekly incentive feature. Rule names are stored on awarded incentives,
 * and thresholds and bonuses are ported verbatim from Rider_BookingsAPI; do not change them.
 */
public final class IncentiveConstants {

    private IncentiveConstants() {
    }

    /** Status of a newly awarded incentive (stored value). */
    public static final String STATUS_PENDING = "PENDING";

    /** HIGH_RATING rule: average rating at or above the threshold earns the bonus. */
    public static final String RULE_HIGH_RATING = "HIGH_RATING";
    public static final double HIGH_RATING_THRESHOLD = 4.8;
    public static final BigDecimal HIGH_RATING_BONUS = new BigDecimal("150.00");

    /** TRIP_COUNT rule: tiered bonus by trips completed this week. */
    public static final String RULE_TRIP_COUNT = "TRIP_COUNT";
    public static final int TRIP_COUNT_TIER_1_TRIPS = 10;
    public static final int TRIP_COUNT_TIER_2_TRIPS = 20;
    public static final int TRIP_COUNT_TIER_3_TRIPS = 30;
    public static final BigDecimal TRIP_COUNT_TIER_1_BONUS = new BigDecimal("100.00");
    public static final BigDecimal TRIP_COUNT_TIER_2_BONUS = new BigDecimal("250.00");
    public static final BigDecimal TRIP_COUNT_TIER_3_BONUS = new BigDecimal("500.00");
    public static final BigDecimal NO_BONUS = new BigDecimal("0.00");

    /** ZERO_CANCELLATION rule: a streak of trips without a cancellation earns the bonus. */
    public static final String RULE_ZERO_CANCELLATION = "ZERO_CANCELLATION";
    public static final int ZERO_CANCELLATION_STREAK = 20;
    public static final BigDecimal ZERO_CANCELLATION_BONUS = new BigDecimal("200.00");
}
