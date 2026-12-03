package com.railcab.franchise.domain.commission;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.railcab.franchise.domain.Paging;

/** Port to the append-only ledger; every call is limited to one organization. There is deliberately no update and no delete. */
public interface LedgerStore {

    /** Which entries to list; every part is optional. {@code from} is inclusive, {@code to} exclusive. */
    record Filter(String franchiseId, CommissionParty party, String partyRef, String eventType, Instant from, Instant to) {
    }

    /** What one party has in one currency over a period, and how many entries make it up. */
    record PartyTotal(String currency, CommissionParty party, BigDecimal amount, long entries) {
    }

    /** Stores the entry unless one with the same (event, party, partyRef) exists; true when it was stored. */
    boolean append(LedgerEntry entry);

    /** The original (not reversing) entries of an event, oldest first. */
    List<LedgerEntry> originalsOfEvent(String tenantId, String eventId);

    /** Every entry of an event, oldest first. */
    List<LedgerEntry> entriesOfEvent(String tenantId, String eventId);

    /**
     * Every entry, under any event id, that undoes one of these entries (a whole reversal or a part refund), oldest first. Empty for
     * no ids.
     */
    List<LedgerEntry> reversalsOf(String tenantId, java.util.Collection<String> originalEntryIds);

    /** What each party has in total for the franchise, reversals included. */
    Map<CommissionParty, BigDecimal> totalsByParty(String tenantId, String franchiseId);

    /** Entries newest first (stable on id), one page. */
    Paging.Result<LedgerEntry> search(String tenantId, Filter filter, Paging.Query page);

    /** Totals per currency and party for the entries that match, reversals included. */
    List<PartyTotal> totals(String tenantId, Filter filter);

    /** What the party reference has booked in the franchise under the party and currency (reversals included). */
    BigDecimal balance(String tenantId, String franchiseId, CommissionParty party, String partyRef, String currency);
}
