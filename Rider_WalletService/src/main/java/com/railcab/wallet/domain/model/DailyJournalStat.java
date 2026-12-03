package com.railcab.wallet.domain.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * The journals of one type posted on one calendar day, and what they were worth.
 *
 * @param day         the day, in the zone the dashboard is read in
 * @param journalType the journal type name, or {@link #ALL_TYPES} for the day's totals over every type
 * @param journals    how many journals were posted
 * @param amount      the sum of their total amounts
 */
public record DailyJournalStat(LocalDate day, String journalType, long journals, BigDecimal amount) {

    /** The type name of the totals row every computed day has; its presence marks the day as computed. */
    public static final String ALL_TYPES = "*";

    public boolean isTotal() {
        return ALL_TYPES.equals(journalType);
    }
}
