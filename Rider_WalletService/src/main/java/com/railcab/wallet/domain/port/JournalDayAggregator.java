package com.railcab.wallet.domain.port;

import com.railcab.wallet.domain.model.DailyJournalStat;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

/** Port that counts the journals of a range of days from the journals themselves (the source of truth), per organization. */
public interface JournalDayAggregator {

    /**
     * The journals posted on each day of the range, per organization and type; a day or type with none is absent.
     *
     * @param from first day, inclusive
     * @param to   last day, inclusive
     * @param zone the zone that defines a calendar day
     * @return tenant id to its per-day, per-type figures
     */
    Map<String, List<DailyJournalStat>> aggregate(LocalDate from, LocalDate to, ZoneId zone);
}
