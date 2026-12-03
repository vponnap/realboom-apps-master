package com.railcab.wallet.domain.model;

/**
 * Life of an agent or franchise payout (docs/FRANCHISE_PLAN.md step 9). PENDING_APPROVAL: asked for, the amount is reserved
 * against the settled earnings, waiting for a second person in Rider_WorkflowService. APPROVED: the EARNINGS_PAYOUT journal moved
 * the money to payout clearing (to be sent to the bank). PAID: the bank transfer is confirmed. RETURNED: the bank sent it back
 * (EARNINGS_PAYOUT_RETURN put it back in the earnings). REJECTED: refused before any money moved.
 */
public enum PayoutStatus {
    PENDING_APPROVAL,
    APPROVED,
    PAID,
    RETURNED,
    REJECTED
}
