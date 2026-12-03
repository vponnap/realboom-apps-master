package com.rider.driverearningsservice.incentive.rule;

import java.time.LocalDate;

/**
 * Ported from Rider_BookingsAPI's DriverIncentiveContext, with two fixes over the monolith
 * (per this session's explicit direction):
 * - {@code averageRating} is the driver's real rating from Rider_CustomerService, not the
 *   monolith's hardcoded 4.0.
 * - {@code tripsWithoutCancellation} is a genuine consecutive-trips-since-last-cancellation
 *   streak computed from ride history, not the monolith's bug where this field was
 *   accidentally passed the same value as {@code tripsThisWeek}.
 */
public record DriverIncentiveContext(
        String driverId,
        int tripsThisWeek,
        double averageRating,
        int tripsWithoutCancellation,
        LocalDate weekStartDate
) {
}
