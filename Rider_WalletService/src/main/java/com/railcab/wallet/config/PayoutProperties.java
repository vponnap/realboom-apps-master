package com.railcab.wallet.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;

/**
 * Agent and franchise payouts ({@code railcab.wallet.payout.*}), docs/FRANCHISE_PLAN.md step 9.
 *
 * @param approvalThreshold payouts at or above this amount go through maker-checker in Rider_WorkflowService; 0 (the default)
 *                          means every payout needs approval
 * @param flowKey           the approval flow that reviews a payout (default {@value #DEFAULT_FLOW_KEY})
 */
@ConfigurationProperties(prefix = "railcab.wallet.payout")
public record PayoutProperties(BigDecimal approvalThreshold, String flowKey) {

    /** Default approval flow of a payout in Rider_WorkflowService. */
    public static final String DEFAULT_FLOW_KEY = "wallet-payout-approval";

    /** Applies the defaults: every payout needs approval. */
    public PayoutProperties {
        approvalThreshold = approvalThreshold == null || approvalThreshold.signum() < 0 ? BigDecimal.ZERO : approvalThreshold;
        flowKey = flowKey == null || flowKey.isBlank() ? DEFAULT_FLOW_KEY : flowKey.trim();
    }
}
