package com.rider.rideservice.admin.trend;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Port to the stored daily ride numbers. A cache of the rides: it can be emptied and rebuilt at any time. */
public interface RideDailyStatsStore {

    /**
     * The stored numbers a caller may see, one entry per day that has any, oldest first. A caller sees its own organization's
     * numbers and those of rides that belong to no organization; an unrestricted caller sees every organization's, added up.
     *
     * @param unrestricted true for a caller that is not limited to one organization
     * @param tenantId     the caller's organization (ignored when unrestricted; null for unowned rides only)
     * @param from         first day, inclusive
     * @param to           last day, inclusive
     */
    List<DailyRideStat> read(boolean unrestricted, String tenantId, LocalDate from, LocalDate to);

    /** Writes the numbers of one organization's day, replacing what was stored for it. */
    void upsert(String tenantKey, DailyRideStat stat);

    /** The organizations that have stored numbers in the range (so a day that lost all its rides can be set back to zero). */
    Set<String> tenantKeys(LocalDate from, LocalDate to);

    /** The oldest day that has stored numbers, or empty when nothing is stored yet. */
    Optional<LocalDate> oldestDay();
}
