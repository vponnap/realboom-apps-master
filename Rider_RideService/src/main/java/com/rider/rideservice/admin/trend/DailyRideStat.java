package com.rider.rideservice.admin.trend;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * The rides created on one calendar day.
 *
 * @param day       the day, in the legacy business zone
 * @param requested rides created that day
 * @param completed of those, rides that finished
 * @param cancelled of those, rides that were cancelled, expired or found no driver
 * @param revenue   the final fare (estimated fare when none is set yet) of the completed rides, rupees
 */
public record DailyRideStat(LocalDate day, long requested, long completed, long cancelled, BigDecimal revenue) {

    /** A day with no rides. */
    public static DailyRideStat empty(LocalDate day) {
        return new DailyRideStat(day, 0, 0, 0, BigDecimal.ZERO.setScale(RideTrendConstants.REVENUE_SCALE));
    }
}
