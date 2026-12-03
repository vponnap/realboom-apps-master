package com.railcab.train.admin.dashboard.rollup;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Port to the stored daily dashboard numbers. A cache of the bookings: it can be emptied and rebuilt at any time. */
public interface TrainDailyStatsStore {

    /**
     * The stored numbers a caller may see, one entry per day that has any, oldest first. A caller sees its own organization's
     * numbers and those of bookings that belong to no organization; an unrestricted caller sees every organization's, added up.
     *
     * @param tenantId     the caller's organization (ignored when {@code unrestricted})
     * @param unrestricted true for a platform administrator
     * @param from         first day, inclusive
     * @param to           last day, inclusive
     */
    List<DailyBookingStat> read(String tenantId, boolean unrestricted, LocalDate from, LocalDate to);

    /** Writes the numbers of one organization's day, replacing what was stored for it. */
    void upsert(String tenantKey, DailyBookingStat stat);

    /** The organizations that have stored numbers in the range (so a day that lost all its bookings can be set back to zero). */
    Set<String> tenantKeys(LocalDate from, LocalDate to);

    /** The oldest day that has stored numbers, or empty when nothing is stored yet. */
    Optional<LocalDate> oldestDay();
}
