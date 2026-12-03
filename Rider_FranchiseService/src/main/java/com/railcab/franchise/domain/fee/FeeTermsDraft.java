package com.railcab.franchise.domain.fee;

import java.math.BigDecimal;

/**
 * A fee as typed, before it is checked. {@code gstRateBp} may be left out for INCLUSIVE and EXCLUSIVE: the platform's default
 * rate is then written into the rule, so a later change of that setting never alters rules already made.
 */
public record FeeTermsDraft(FeeValueType feeType, BigDecimal fixedAmount, Integer percentageBp, PercentageBase percentageBase,
                            BigDecimal minAmount, BigDecimal maxAmount, GstTreatment gstTreatment, Integer gstRateBp) {

    /** The checked fee; a missing GST rate is filled from {@code defaultGstRateBp} when GST applies. */
    public FeeTerms toTerms(int defaultGstRateBp) {
        GstTreatment treatment = gstTreatment == null ? GstTreatment.NOT_APPLICABLE : gstTreatment;
        Integer rate = treatment == GstTreatment.NOT_APPLICABLE || gstRateBp != null ? gstRateBp : Integer.valueOf(defaultGstRateBp);
        return new FeeTerms(feeType, fixedAmount, percentageBp, percentageBase, minAmount, maxAmount, treatment, rate);
    }
}
