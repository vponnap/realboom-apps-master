package com.railcab.franchise.domain.reconciliation;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Set;

import com.railcab.franchise.domain.commission.LedgerEntry;

/** Reads Franchise's own split log (the commission ledger's sale entries) for the reconciliation. Every read is per organization. */
public interface SplitLog {

    /** The original (not reversing) entries posted in [from, to), oldest first, at most {@code limit}. */
    List<LedgerEntry> originalsPostedBetween(String tenantId, Instant from, Instant to, int limit);

    /** The original entries of these events, whatever day they were posted. */
    List<LedgerEntry> originalsOf(String tenantId, Collection<String> eventIds);

    /** Which of these events were reversed as a whole (a reversal event exists for them). */
    Set<String> reversed(String tenantId, Collection<String> eventIds);

    /** Organizations with ledger entries posted since {@code since}, at most {@code limit}. */
    List<String> tenantsWithEntriesSince(Instant since, int limit);
}
