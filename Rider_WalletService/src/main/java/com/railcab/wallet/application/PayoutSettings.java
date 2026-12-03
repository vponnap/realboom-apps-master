package com.railcab.wallet.application;

import com.railcab.wallet.domain.model.Money;

/**
 * Agent and franchise payouts as the use case sees them (built from {@code railcab.wallet.payout.*} by the configuration layer).
 *
 * @param approvalThreshold a payout at or above it needs a second person's approval; zero means every payout does
 * @param flowKey           the Rider_WorkflowService flow that reviews payouts
 */
public record PayoutSettings(Money approvalThreshold, String flowKey) {

    /** @return true when a payout of this amount goes to maker-checker before any money moves */
    public boolean requiresApproval(Money amount) {
        return !approvalThreshold.isPositive() || !amount.lessThan(approvalThreshold);
    }
}
