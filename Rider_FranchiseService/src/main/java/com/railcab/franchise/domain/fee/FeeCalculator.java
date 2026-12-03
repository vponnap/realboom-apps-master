package com.railcab.franchise.domain.fee;

import java.math.BigDecimal;
import java.math.RoundingMode;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.commission.CommissionConstants;

/**
 * Works a fee out. Pure: money only as {@link BigDecimal}, rounding by the mode the caller passes.
 * The stated value is the fixed amount, or {@code base x basisPoints / 10000}; the minimum and maximum hold it, and only then
 * is GST split off: INCLUSIVE means the stated value is the gross and GST is taken out of it, EXCLUSIVE means the stated
 * value is the net and GST is added.
 */
public final class FeeCalculator {

    private FeeCalculator() {
    }

    /** An amount split into taxable part, GST and payable part. */
    public record GstSplit(BigDecimal net, BigDecimal gst, BigDecimal gross) {
    }

    /**
     * @param base the amount a percentage fee is taken of (ignored by a fixed fee); must be above zero for a percentage fee
     * @throws FranchiseException (INVALID) for a percentage fee on a base of zero or less
     */
    public static FeeBreakdown calculate(FeeTerms terms, BigDecimal base, RoundingMode mode) {
        BigDecimal stated;
        if (terms.feeType() == FeeValueType.FIXED) {
            stated = terms.fixedAmount();
        } else {
            if (base == null || base.signum() <= 0) {
                throw FranchiseException.invalid("The amount to take the fee of must be above zero");
            }
            stated = base.multiply(BigDecimal.valueOf(terms.percentageBp()))
                    .divide(BigDecimal.valueOf(CommissionConstants.BASIS_POINTS_TOTAL), CommissionConstants.MONEY_SCALE, mode);
            if (terms.minAmount() != null && stated.compareTo(terms.minAmount()) < 0) {
                stated = terms.minAmount();
            }
            if (terms.maxAmount() != null && stated.compareTo(terms.maxAmount()) > 0) {
                stated = terms.maxAmount();
            }
        }
        GstSplit split = splitGst(stated, terms.gstTreatment(), terms.gstRateBp(), mode);
        return new FeeBreakdown(stated, split.net(), split.gst(), split.gross());
    }

    /**
     * Splits an amount by GST. INCLUSIVE: gross = amount, net = amount / (1 + rate) rounded, gst = gross - net.
     * EXCLUSIVE: net = amount, gst = net x rate rounded, gross = net + gst. NOT_APPLICABLE: gst is zero.
     */
    public static GstSplit splitGst(BigDecimal amount, GstTreatment treatment, Integer rateBp, RoundingMode mode) {
        BigDecimal exact = amount.setScale(CommissionConstants.MONEY_SCALE, mode);
        BigDecimal zero = BigDecimal.ZERO.setScale(CommissionConstants.MONEY_SCALE);
        if (treatment == GstTreatment.NOT_APPLICABLE || rateBp == null) {
            return new GstSplit(exact, zero, exact);
        }
        BigDecimal rate = BigDecimal.valueOf(rateBp).movePointLeft(4);
        if (treatment == GstTreatment.INCLUSIVE) {
            BigDecimal net = exact.divide(BigDecimal.ONE.add(rate), CommissionConstants.GST_DIVISION_SCALE, mode)
                    .setScale(CommissionConstants.MONEY_SCALE, mode);
            return new GstSplit(net, exact.subtract(net), exact);
        }
        BigDecimal gst = exact.multiply(rate).setScale(CommissionConstants.MONEY_SCALE, mode);
        return new GstSplit(exact, gst, exact.add(gst));
    }
}
