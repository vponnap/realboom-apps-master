package com.railcab.wallet.domain.model;

import java.time.Instant;
import java.util.UUID;

/**
 * A batch of credits that landed in a customer wallet from one source (design section 5.5).
 *
 * @param id                lot id
 * @param customerAccountId CUSTOMER_WALLET account
 * @param sourceJournalId   journal that created the lot
 * @param sourceAppCode     app the credits came from
 * @param sourceType        kind of source
 * @param sourceAgentId     agent who loaded the credits, if any
 * @param originalAmount    amount when created
 * @param remainingAmount   amount not yet drawn
 * @param expiresAt         expiry (unused in v1)
 * @param createdAt         creation time
 */
public record CreditLot(UUID id, UUID customerAccountId, UUID sourceJournalId, String sourceAppCode,
                        LotSourceType sourceType, String sourceAgentId, Money originalAmount, Money remainingAmount,
                        Instant expiresAt, Instant createdAt) {

    /** @return a copy with a new remaining amount */
    public CreditLot withRemaining(Money remaining) {
        return new CreditLot(id, customerAccountId, sourceJournalId, sourceAppCode, sourceType, sourceAgentId,
                originalAmount, remaining, expiresAt, createdAt);
    }
}
