package com.railcab.franchise.domain.fee;

import java.math.BigDecimal;
import java.math.RoundingMode;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.commission.CommissionConstants;

/**
 * How a fee is worked out: a fixed amount, or basis points of a named base, optionally held between a minimum and a maximum
 * (percentage fees only), and what GST does to it. Exactly the matching value is set: FIXED has an amount above zero and no
 * basis points or base; PERCENTAGE has 1 to 10000 basis points and a base and no amount. GST rate is 1 to 10000 basis points
 * for INCLUSIVE and EXCLUSIVE and absent for NOT_APPLICABLE.
 */
public record FeeTerms(FeeValueType feeType, BigDecimal fixedAmount, Integer percentageBp, PercentageBase percentageBase,
                       BigDecimal minAmount, BigDecimal maxAmount, GstTreatment gstTreatment, Integer gstRateBp) {

    public FeeTerms {
        if (feeType == null) {
            throw FranchiseException.invalid("The fee type is required");
        }
        fixedAmount = scaled(fixedAmount);
        minAmount = scaled(minAmount);
        maxAmount = scaled(maxAmount);
        if (feeType == FeeValueType.FIXED) {
            if (fixedAmount == null || fixedAmount.signum() <= 0) {
                throw FranchiseException.invalid("A fixed fee needs an amount above zero");
            }
            if (percentageBp != null || percentageBase != null) {
                throw FranchiseException.invalid("A fixed fee has no percentage or percentage base");
            }
            if (minAmount != null || maxAmount != null) {
                throw FranchiseException.invalid("Minimum and maximum apply to percentage fees only");
            }
        } else {
            if (percentageBp == null || percentageBp < 1 || percentageBp > CommissionConstants.BASIS_POINTS_TOTAL) {
                throw FranchiseException.invalid("A percentage fee needs 1 to " + CommissionConstants.BASIS_POINTS_TOTAL + " basis points");
            }
            if (fixedAmount != null) {
                throw FranchiseException.invalid("A percentage fee has no fixed amount");
            }
            if (percentageBase == null) {
                throw FranchiseException.invalid("A percentage fee needs a percentage base");
            }
            if ((minAmount != null && minAmount.signum() < 0) || (maxAmount != null && maxAmount.signum() < 0)) {
                throw FranchiseException.invalid("Minimum and maximum cannot be negative");
            }
            if (minAmount != null && maxAmount != null && minAmount.compareTo(maxAmount) > 0) {
                throw FranchiseException.invalid("The minimum is above the maximum");
            }
        }
        if (gstTreatment == null) {
            throw FranchiseException.invalid("The GST treatment is required");
        }
        if (gstTreatment == GstTreatment.NOT_APPLICABLE) {
            if (gstRateBp != null) {
                throw FranchiseException.invalid("A fee without GST has no GST rate");
            }
        } else if (gstRateBp == null || gstRateBp < 1 || gstRateBp > CommissionConstants.BASIS_POINTS_TOTAL) {
            throw FranchiseException.invalid("The GST rate must be 1 to " + CommissionConstants.BASIS_POINTS_TOTAL + " basis points");
        }
    }

    private static BigDecimal scaled(BigDecimal value) {
        return value == null ? null : value.setScale(CommissionConstants.MONEY_SCALE, RoundingMode.HALF_UP);
    }
}
