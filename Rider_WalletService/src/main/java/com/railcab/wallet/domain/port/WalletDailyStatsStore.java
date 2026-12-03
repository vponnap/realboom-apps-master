package com.railcab.wallet.domain.port;

import com.railcab.wallet.domain.model.DailyJournalStat;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Port to the stored daily ledger numbers. A cache of the journals: it can be emptied and rebuilt at any time. */
public interface WalletDailyStatsStore {

    /** The stored figures of one organization in the range, oldest day first; each computed day includes its totals row. */
    List<DailyJournalStat> read(String tenantId, LocalDate from, LocalDate to);

    /** Replaces everything stored for one organization's day with these figures (which include the totals row). */
    void replaceDay(String tenantId, LocalDate day, List<DailyJournalStat> stats);

    /** The organizations that have stored figures in the range (so a day that lost its journals can be reset). */
    Set<String> tenantIds(LocalDate from, LocalDate to);

    /** The oldest day that has stored figures, or empty when nothing is stored yet. */
    Optional<LocalDate> oldestDay();
}
