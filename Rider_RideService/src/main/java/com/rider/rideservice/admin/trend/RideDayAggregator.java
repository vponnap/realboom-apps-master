package com.rider.rideservice.admin.trend;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Port that counts the rides of a range of days from the rides themselves, per organization. */
public interface RideDayAggregator {

    /**
     * The rides created on each day of the range, per organization; a day with none is absent.
     *
     * @param from         first day, inclusive
     * @param to           last day, inclusive
     * @param unrestricted true to count every organization's rides
     * @param tenantId     the organization to count (with the unowned rides) when not unrestricted; null for unowned rides only
     * @return organization key (see {@link RideTrendConstants#SHARED_TENANT}) to its days
     */
    Map<String, List<DailyRideStat>> aggregate(LocalDate from, LocalDate to, boolean unrestricted, String tenantId);
}
