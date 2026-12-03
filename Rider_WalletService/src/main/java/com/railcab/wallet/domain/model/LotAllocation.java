package com.railcab.wallet.domain.model;

import java.time.Instant;
import java.util.UUID;

/**
 * The part of a lot drawn by one journal (design section 5.6).
 *
 * @param id               allocation id
 * @param journalId        journal that drew (or, for a captured hold, consumed) the credits
 * @param lotId            lot drawn from
 * @param holdId           hold that reserved the credits, if any
 * @param amount           amount drawn
 * @param refundedAmount   part of {@code amount} already given back by refunds
 * @param consumingAppCode app that consumed the credits
 * @param status           HELD, ALLOCATED or RELEASED
 * @param createdAt        creation time
 */
public record LotAllocation(UUID id, UUID journalId, UUID lotId, UUID holdId, Money amount, Money refundedAmount,
                            String consumingAppCode, AllocationStatus status, Instant createdAt) {

    /** @return amount still consumed (drawn minus refunded) */
    public Money netAmount() {
        return amount.minus(refundedAmount);
    }

    /** @return a copy with another status and journal */
    public LotAllocation with(AllocationStatus newStatus, UUID newJournalId, Money newAmount) {
        return new LotAllocation(id, newJournalId, lotId, holdId, newAmount, refundedAmount, consumingAppCode,
                newStatus, createdAt);
    }

    /** @return a copy with a new refunded amount */
    public LotAllocation withRefunded(Money refunded) {
        return new LotAllocation(id, journalId, lotId, holdId, amount, refunded, consumingAppCode, status, createdAt);
    }
}
