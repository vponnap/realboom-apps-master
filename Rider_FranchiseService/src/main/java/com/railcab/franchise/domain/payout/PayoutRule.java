package com.railcab.franchise.domain.payout;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.commission.CommissionConstants;
import com.railcab.franchise.domain.fee.FeeTerms;
import com.railcab.franchise.domain.rule.RuleScope;

/**
 * The smallest payout and the fee taken from a payout, for a scope in a period. Both are optional: no minimum means any amount
 * above zero, no fee means the whole amount is paid. The fee is worked out on the requested amount (percentage base
 * PAYOUT_AMOUNT) with its own GST treatment, and taken from the amount paid out.
 *
 * @param minimumAmount smallest amount that can be requested, null for none
 * @param fee           the payout fee, null for none
 * @param ruleVersion   1, 2, ... within the scope; assigned when stored
 * @param version       optimistic lock counter, send it back when changing the row
 */
public record PayoutRule(String id, String tenantId, RuleScope scope, BigDecimal minimumAmount, FeeTerms fee, String currency,
                         int ruleVersion, LocalDate effectiveFrom, LocalDate effectiveTo, long version) {

    public PayoutRule {
        if (minimumAmount != null) {
            if (minimumAmount.signum() < 0) {
                throw FranchiseException.invalid("The minimum payout cannot be negative");
            }
            minimumAmount = minimumAmount.setScale(CommissionConstants.MONEY_SCALE, RoundingMode.HALF_UP);
        }
    }

    /** The same rule with another period. */
    public PayoutRule withPeriod(LocalDate from, LocalDate to) {
        return new PayoutRule(id, tenantId, scope, minimumAmount, fee, currency, ruleVersion, from, to, version);
    }
}
