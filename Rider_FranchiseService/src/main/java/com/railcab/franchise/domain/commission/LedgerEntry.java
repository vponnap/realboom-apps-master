package com.railcab.franchise.domain.commission;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * One line of the append-only ledger. A correction is a new entry with a negative amount whose
 * {@code reversesEntryId} names the entry it undoes; an entry is never changed or deleted. At most one entry exists per
 * (organization, event, party, partyRef): that is what makes posting the same event twice harmless. {@code franchiseId} is null
 * for a company-run sale (operated by the organization itself).
 */
public record LedgerEntry(String id, String tenantId, String franchiseId, String eventId, String eventType, CommissionParty party,
                          String partyRef, BigDecimal amount, String currency, String planId, int planVersion, Instant postedAt,
                          String reversesEntryId) {

    /** Who operated the sale: the franchise, or the organization when there is none. */
    public SaleOperatorType operatorType() {
        return SaleOperatorType.of(franchiseId);
    }

    /** The entry that undoes this one under the given event id. */
    public LedgerEntry reversal(String reversalId, String reversalEventId, Instant at) {
        return new LedgerEntry(reversalId, tenantId, franchiseId, reversalEventId, eventType, party, partyRef, amount.negate(), currency,
                planId, planVersion, at, id);
    }
}
