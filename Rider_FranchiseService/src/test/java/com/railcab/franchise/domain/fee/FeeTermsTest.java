package com.railcab.franchise.domain.fee;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import com.railcab.franchise.domain.FranchiseException;

/** A fee carries exactly the matching value, a sane range, and a GST rate only when GST applies. */
class FeeTermsTest {

    private static void invalid(Runnable create, String messagePart) {
        assertThatThrownBy(create::run).isInstanceOf(FranchiseException.class).hasMessageContaining(messagePart);
    }

    @Test
    void aFixedFeeNeedsAnAmountAboveZeroAndNothingElseOfAPercentage() {
        FeeTerms ok = new FeeTerms(FeeValueType.FIXED, new BigDecimal("100"), null, null, null, null, GstTreatment.NOT_APPLICABLE, null);
        assertThat(ok.fixedAmount()).isEqualByComparingTo("100.00");

        invalid(() -> new FeeTerms(null, new BigDecimal("1"), null, null, null, null, GstTreatment.NOT_APPLICABLE, null), "fee type");
        invalid(() -> new FeeTerms(FeeValueType.FIXED, null, null, null, null, null, GstTreatment.NOT_APPLICABLE, null), "amount above zero");
        invalid(() -> new FeeTerms(FeeValueType.FIXED, BigDecimal.ZERO, null, null, null, null, GstTreatment.NOT_APPLICABLE, null), "amount above zero");
        invalid(() -> new FeeTerms(FeeValueType.FIXED, new BigDecimal("1"), 100, null, null, null, GstTreatment.NOT_APPLICABLE, null), "no percentage");
        invalid(() -> new FeeTerms(FeeValueType.FIXED, new BigDecimal("1"), null, PercentageBase.PAYOUT_AMOUNT, null, null, GstTreatment.NOT_APPLICABLE, null), "no percentage");
        invalid(() -> new FeeTerms(FeeValueType.FIXED, new BigDecimal("1"), null, null, new BigDecimal("1"), null, GstTreatment.NOT_APPLICABLE, null), "percentage fees only");
    }

    @Test
    void aPercentageFeeNeedsBasisPointsFromOneToTenThousandAndABaseAndNoAmount() {
        assertThat(new FeeTerms(FeeValueType.PERCENTAGE, null, 10000, PercentageBase.GROSS_SUBSCRIPTION, null, null, GstTreatment.NOT_APPLICABLE, null).percentageBp())
                .isEqualTo(10000);

        invalid(() -> new FeeTerms(FeeValueType.PERCENTAGE, null, null, PercentageBase.GROSS_SUBSCRIPTION, null, null, GstTreatment.NOT_APPLICABLE, null), "1 to 10000");
        invalid(() -> new FeeTerms(FeeValueType.PERCENTAGE, null, 0, PercentageBase.GROSS_SUBSCRIPTION, null, null, GstTreatment.NOT_APPLICABLE, null), "1 to 10000");
        invalid(() -> new FeeTerms(FeeValueType.PERCENTAGE, null, 10001, PercentageBase.GROSS_SUBSCRIPTION, null, null, GstTreatment.NOT_APPLICABLE, null), "1 to 10000");
        invalid(() -> new FeeTerms(FeeValueType.PERCENTAGE, new BigDecimal("5"), 100, PercentageBase.GROSS_SUBSCRIPTION, null, null, GstTreatment.NOT_APPLICABLE, null), "no fixed amount");
        invalid(() -> new FeeTerms(FeeValueType.PERCENTAGE, null, 100, null, null, null, GstTreatment.NOT_APPLICABLE, null), "percentage base");
    }

    @Test
    void theMinimumCannotBeNegativeOrAboveTheMaximum() {
        invalid(() -> new FeeTerms(FeeValueType.PERCENTAGE, null, 100, PercentageBase.PAYOUT_AMOUNT, new BigDecimal("-1"), null, GstTreatment.NOT_APPLICABLE, null), "negative");
        invalid(() -> new FeeTerms(FeeValueType.PERCENTAGE, null, 100, PercentageBase.PAYOUT_AMOUNT, null, new BigDecimal("-1"), GstTreatment.NOT_APPLICABLE, null), "negative");
        invalid(() -> new FeeTerms(FeeValueType.PERCENTAGE, null, 100, PercentageBase.PAYOUT_AMOUNT, new BigDecimal("10"), new BigDecimal("5"), GstTreatment.NOT_APPLICABLE, null),
                "minimum is above the maximum");
        assertThat(new FeeTerms(FeeValueType.PERCENTAGE, null, 100, PercentageBase.PAYOUT_AMOUNT, new BigDecimal("5"), new BigDecimal("5"), GstTreatment.NOT_APPLICABLE, null).maxAmount())
                .isEqualByComparingTo("5");
    }

    @Test
    void theGstRateIsRequiredWhenGstAppliesAndAbsentWhenItDoesNot() {
        invalid(() -> new FeeTerms(FeeValueType.FIXED, new BigDecimal("1"), null, null, null, null, null, null), "GST treatment");
        invalid(() -> new FeeTerms(FeeValueType.FIXED, new BigDecimal("1"), null, null, null, null, GstTreatment.NOT_APPLICABLE, 1800), "no GST rate");
        invalid(() -> new FeeTerms(FeeValueType.FIXED, new BigDecimal("1"), null, null, null, null, GstTreatment.INCLUSIVE, null), "GST rate");
        invalid(() -> new FeeTerms(FeeValueType.FIXED, new BigDecimal("1"), null, null, null, null, GstTreatment.EXCLUSIVE, 0), "GST rate");
        invalid(() -> new FeeTerms(FeeValueType.FIXED, new BigDecimal("1"), null, null, null, null, GstTreatment.EXCLUSIVE, 10001), "GST rate");
    }

    @Test
    void aDraftTakesTheDefaultGstRateOnlyWhenGstAppliesAndNoneIsGiven() {
        FeeTermsDraft inclusive = new FeeTermsDraft(FeeValueType.FIXED, new BigDecimal("10"), null, null, null, null, GstTreatment.INCLUSIVE, null);
        FeeTermsDraft explicit = new FeeTermsDraft(FeeValueType.FIXED, new BigDecimal("10"), null, null, null, null, GstTreatment.EXCLUSIVE, 500);
        FeeTermsDraft none = new FeeTermsDraft(FeeValueType.FIXED, new BigDecimal("10"), null, null, null, null, null, null);

        assertThat(inclusive.toTerms(1200).gstRateBp()).isEqualTo(1200);
        assertThat(explicit.toTerms(1200).gstRateBp()).isEqualTo(500);
        assertThat(none.toTerms(1200).gstTreatment()).isEqualTo(GstTreatment.NOT_APPLICABLE);
        assertThat(none.toTerms(1200).gstRateBp()).isNull();
    }
}
