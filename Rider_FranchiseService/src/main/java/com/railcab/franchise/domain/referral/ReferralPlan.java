package com.railcab.franchise.domain.referral;

import java.time.LocalDate;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.commission.ReferralRate;
import com.railcab.franchise.domain.rule.RuleScope;

/**
 * What a referrer earns for a scope in a period (a franchise, a city, a vertical or the platform). It defaults to nothing: where
 * no plan applies, a referrer earns 0. Levels are fixed at 1.
 *
 * @param rate                  FIXED amount or PERCENTAGE basis points per payment
 * @param maxReferralsPerMember most referrals one member may bring, null for no limit
 * @param ruleVersion           1, 2, ... within the scope; assigned when stored
 * @param version               optimistic lock counter, send it back when changing the row
 */
public record ReferralPlan(String id, String tenantId, RuleScope scope, ReferralRate rate, int levels, Integer maxReferralsPerMember,
                           int ruleVersion, LocalDate effectiveFrom, LocalDate effectiveTo, long version) {

    /** The only number of referral levels. */
    public static final int FIXED_LEVELS = 1;

    public ReferralPlan {
        if (levels != FIXED_LEVELS) {
            throw FranchiseException.invalid("Referral plans have exactly " + FIXED_LEVELS + " level");
        }
        if (maxReferralsPerMember != null && maxReferralsPerMember < 1) {
            throw FranchiseException.invalid("The most referrals per member must be 1 or more");
        }
    }

    /** The same plan with another period. */
    public ReferralPlan withPeriod(LocalDate from, LocalDate to) {
        return new ReferralPlan(id, tenantId, scope, rate, levels, maxReferralsPerMember, ruleVersion, from, to, version);
    }
}
