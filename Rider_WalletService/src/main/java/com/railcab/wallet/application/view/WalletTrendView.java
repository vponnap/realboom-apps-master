package com.railcab.wallet.application.view;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Ledger activity per day for the dashboard's trend chart: one shared date axis and one series per journal type (the busiest
 * types by value), each with an amount and a journal count for every day.
 *
 * @param days   the dates, oldest first
 * @param series the busiest journal types
 */
public record WalletTrendView(List<LocalDate> days, List<Series> series) {

    /**
     * @param journalType the journal type name
     * @param amounts     the value of the journals of this type posted each day, one per date
     * @param counts      how many were posted each day, one per date
     */
    public record Series(String journalType, List<BigDecimal> amounts, List<Long> counts) {
    }
}
