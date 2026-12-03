package com.railcab.train.admin.dashboard.rollup;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Port that counts the bookings of a range of days from the bookings themselves, per organization. */
public interface BookingDayAggregator {

    /**
     * The bookings created on each day of the range, per organization; a day with none is absent.
     *
     * @param from first day, inclusive
     * @param to   last day, inclusive
     * @return organization key (see {@link RollupConstants#SHARED_TENANT}) to its days
     */
    Map<String, List<DailyBookingStat>> aggregate(LocalDate from, LocalDate to);
}
