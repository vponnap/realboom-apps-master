package com.railcab.franchise.domain;

import java.math.RoundingMode;

import com.railcab.franchise.domain.commission.CommissionParty;

/**
 * Safe defaults of the commercial model (settings, never constants). They are only starting points: the money rules themselves
 * (fees, commission plans, referral plans, payout rules) are data an administrator edits.
 *
 * @param rewardOption            how the customer reward is funded: A_DAILY_POOL (a share of the day pool) or B_PERCENT_OF_FARE; stored, not used yet
 * @param unearnedCashbackParty   who gets unearned cashback when a plan names nobody
 * @param exclusiveTerritory      whether one city and vertical can have a single franchise; stored, not used yet
 * @param referralDefaultBasisPoints referral commission where no referral plan applies
 * @param insufficientBalance     what happens when a member cannot pay the daily amount: BLOCK_GO_ONLINE or ALLOW_CAPPED_DUE; stored until the wallet phase
 * @param agentCapDefault         most agents when a fee schedule row names none
 * @param defaultGstRateBp        GST in basis points written into a new fee or plan that applies GST and names no rate
 * @param defaultRounding         rounding mode of a new commission plan that names none
 * @param agentShareMinBp         default lowest agent share of a plan that has an agent line and names no bounds
 * @param agentShareMaxBp         default highest agent share, as above
 * @param disbursementEnabled     whether approved payouts are handed to a payment gateway; there is no gateway adapter yet, so true changes nothing
 */
public record CoreSettings(String rewardOption, CommissionParty unearnedCashbackParty, boolean exclusiveTerritory,
                           int referralDefaultBasisPoints, String insufficientBalance, int agentCapDefault, int defaultGstRateBp,
                           RoundingMode defaultRounding, int agentShareMinBp, int agentShareMaxBp, boolean disbursementEnabled) {
}
