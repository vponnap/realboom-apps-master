package com.railcab.wallet.domain.model;

import java.time.Instant;
import java.util.UUID;

/**
 * One payout of an agent's or a franchise's settled earnings to the bank (docs/FRANCHISE_PLAN.md step 9).
 *
 * @param id              payout id (also the reference of its journals)
 * @param tenantId        organization
 * @param ownerType       AGENT or FRANCHISE
 * @param ownerId         the agent's user id or the franchise id
 * @param appCode         the app whose payout clearing account the money goes through
 * @param amount          how much
 * @param status          where it is in its life
 * @param requestedBy     who asked for it (the maker)
 * @param idempotencyKey  the requester's Idempotency-Key (one payout per requester and key)
 * @param requestHash     hash of the request, to tell a retry from a different request under the same key
 * @param note            the requester's note, if any
 * @param changeRequestId the Rider_WorkflowService change request reviewing it, if one was needed
 * @param approvedBy      who approved it (the checker), or {@code AUTO} below the approval threshold
 * @param payoutJournalId the EARNINGS_PAYOUT journal, once approved
 * @param returnJournalId the EARNINGS_PAYOUT_RETURN journal, once returned
 * @param bankReference   the bank's reference, once paid
 * @param statusReason    why it was rejected or returned
 * @param createdAt       when it was asked for
 * @param updatedAt       when it last changed
 */
public record EarningsPayout(UUID id, String tenantId, OwnerType ownerType, String ownerId, String appCode, Money amount,
                             PayoutStatus status, String requestedBy, String idempotencyKey, String requestHash, String note,
                             String changeRequestId, String approvedBy, UUID payoutJournalId, UUID returnJournalId,
                             String bankReference, String statusReason, Instant createdAt, Instant updatedAt) {

    /** @return the account the payout draws on: the agent's or the franchise's payable earnings */
    public AccountType earningsAccountType() {
        return earningsAccountOf(ownerType);
    }

    /** @return the payable earnings account type of a payout owner (AGENT or FRANCHISE) */
    public static AccountType earningsAccountOf(OwnerType ownerType) {
        return switch (ownerType) {
            case AGENT -> AccountType.AGENT_EARNINGS;
            case FRANCHISE -> AccountType.FRANCHISE_EARNINGS;
            default -> throw new IllegalArgumentException("Only agents and franchises are paid out here, not " + ownerType);
        };
    }
}
