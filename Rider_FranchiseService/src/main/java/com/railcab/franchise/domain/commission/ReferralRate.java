package com.railcab.franchise.domain.commission;

import java.math.BigDecimal;
import java.math.RoundingMode;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.fee.FeeValueType;

/**
 * What a referrer earns per payment: basis points of the base (PERCENTAGE) or a fixed amount (FIXED), optionally held between a
 * minimum and a maximum (percentage only). Either way it is paid out of the remainder party's share.
 */
public record ReferralRate(FeeValueType valueType, int basisPoints, BigDecimal fixedAmount, BigDecimal minAmount, BigDecimal maxAmount) {

    /** No referral commission. */
    public static final ReferralRate NONE = new ReferralRate(FeeValueType.PERCENTAGE, 0, null, null, null);

    public ReferralRate {
        if (valueType == null) {
            throw FranchiseException.invalid("The referral value type is required");
        }
        fixedAmount = scaled(fixedAmount);
        minAmount = scaled(minAmount);
        maxAmount = scaled(maxAmount);
        if (valueType == FeeValueType.FIXED) {
            if (fixedAmount == null || fixedAmount.signum() <= 0 || basisPoints != 0 || minAmount != null || maxAmount != null) {
                throw FranchiseException.invalid("A fixed referral needs an amount above zero and no basis points or range");
            }
        } else {
            if (fixedAmount != null || basisPoints < 0 || basisPoints > CommissionConstants.BASIS_POINTS_TOTAL) {
                throw FranchiseException.invalid("A percentage referral needs 0 to " + CommissionConstants.BASIS_POINTS_TOTAL + " basis points and no fixed amount");
            }
            if ((minAmount != null && minAmount.signum() < 0) || (maxAmount != null && maxAmount.signum() < 0)
                    || (minAmount != null && maxAmount != null && minAmount.compareTo(maxAmount) > 0)) {
                throw FranchiseException.invalid("The referral minimum is negative or above its maximum");
            }
        }
    }

    /** A percentage rate with no range. */
    public static ReferralRate percentage(int basisPoints) {
        return new ReferralRate(FeeValueType.PERCENTAGE, basisPoints, null, null, null);
    }

    /** True when the rate pays nothing. */
    public boolean isZero() {
        return valueType == FeeValueType.PERCENTAGE ? basisPoints == 0 : fixedAmount.signum() == 0;
    }

    private static BigDecimal scaled(BigDecimal value) {
        return value == null ? null : value.setScale(CommissionConstants.MONEY_SCALE, RoundingMode.HALF_UP);
    }
}
