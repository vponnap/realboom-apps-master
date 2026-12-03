package com.railcab.franchise.domain.payout;

import java.math.BigDecimal;
import java.time.Instant;

import com.railcab.franchise.domain.commission.CommissionParty;

/**
 * A person's request to be paid what the shadow ledger shows for them.
 *
 * @param partyUserId  the person to be paid (the caller who asked; never taken from the body)
 * @param amount       the amount asked for
 * @param feeNet       payout fee before GST (zero when the rule has no fee)
 * @param feeGst       GST on the payout fee
 * @param feeGross     the whole fee, taken from the amount
 * @param payable      what would be paid out: {@code amount - feeGross}
 * @param ruleId       the payout rule applied, null when none applied; with {@code ruleVersion} it pins the terms the request was priced with
 * @param approvedBy   who decided (also set on a rejection); null while REQUESTED
 * @param gatewayRef   the payment gateway reference, set when disbursement exists (always null for now)
 * @param failureReason why a disbursement failed (always null for now)
 * @param version      optimistic lock counter
 */
public record PayoutRequest(String id, String tenantId, String franchiseId, CommissionParty party, String partyUserId, BigDecimal amount,
                            String currency, BigDecimal feeNet, BigDecimal feeGst, BigDecimal feeGross, BigDecimal payable,
                            PayoutStatus status, String requestedBy, String approvedBy, Instant decidedAt, String decisionNote,
                            String ruleId, Integer ruleVersion, String gatewayRef, String failureReason, Instant createdAt, long version) {
}
