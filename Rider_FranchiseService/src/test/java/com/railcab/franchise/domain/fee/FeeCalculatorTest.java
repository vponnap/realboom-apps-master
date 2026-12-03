package com.railcab.franchise.domain.fee;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.junit.jupiter.api.Test;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.fee.FeeCalculator.GstSplit;

/** Golden cases of the fee calculator: fixed and percentage fees, caps before GST, both GST treatments, rounding. */
class FeeCalculatorTest {

    private static FeeTerms fixed(String amount, GstTreatment gst, Integer rateBp) {
        return new FeeTerms(FeeValueType.FIXED, new BigDecimal(amount), null, null, null, null, gst, rateBp);
    }

    private static FeeTerms percent(int bp, String min, String max, GstTreatment gst, Integer rateBp) {
        return new FeeTerms(FeeValueType.PERCENTAGE, null, bp, PercentageBase.GROSS_SUBSCRIPTION, min == null ? null : new BigDecimal(min),
                max == null ? null : new BigDecimal(max), gst, rateBp);
    }

    @Test
    void oneLakhInclusiveOfEighteenPercentGstIsNetEightyFourThousandAndGstFifteenThousand() {
        FeeBreakdown fee = FeeCalculator.calculate(fixed("100000", GstTreatment.INCLUSIVE, 1800), null, RoundingMode.HALF_UP);

        assertThat(fee.stated()).isEqualByComparingTo("100000.00");
        assertThat(fee.net()).isEqualByComparingTo("84745.76");
        assertThat(fee.gst()).isEqualByComparingTo("15254.24");
        assertThat(fee.gross()).isEqualByComparingTo("100000.00");
        assertThat(fee.net().add(fee.gst())).isEqualByComparingTo(fee.gross());
    }

    @Test
    void oneLakhExclusiveOfEighteenPercentGstAddsEighteenThousand() {
        FeeBreakdown fee = FeeCalculator.calculate(fixed("100000", GstTreatment.EXCLUSIVE, 1800), null, RoundingMode.HALF_UP);

        assertThat(fee.net()).isEqualByComparingTo("100000.00");
        assertThat(fee.gst()).isEqualByComparingTo("18000.00");
        assertThat(fee.gross()).isEqualByComparingTo("118000.00");
    }

    @Test
    void withoutGstTheWholeFeeIsNet() {
        FeeBreakdown fee = FeeCalculator.calculate(fixed("2500.50", GstTreatment.NOT_APPLICABLE, null), null, RoundingMode.HALF_UP);

        assertThat(fee.net()).isEqualByComparingTo("2500.50");
        assertThat(fee.gst()).isEqualByComparingTo("0");
        assertThat(fee.gross()).isEqualByComparingTo("2500.50");
    }

    @Test
    void aPercentageFeeIsTakenOfTheBaseThenSplitByGstInBothTreatments() {
        FeeTerms inclusive = percent(250, null, null, GstTreatment.INCLUSIVE, 1800);
        FeeTerms exclusive = percent(250, null, null, GstTreatment.EXCLUSIVE, 1800);

        FeeBreakdown in = FeeCalculator.calculate(inclusive, new BigDecimal("10000"), RoundingMode.HALF_UP);
        FeeBreakdown ex = FeeCalculator.calculate(exclusive, new BigDecimal("10000"), RoundingMode.HALF_UP);

        assertThat(in.stated()).isEqualByComparingTo("250.00");
        assertThat(in.net()).isEqualByComparingTo("211.86");
        assertThat(in.gst()).isEqualByComparingTo("38.14");
        assertThat(in.gross()).isEqualByComparingTo("250.00");
        assertThat(ex.net()).isEqualByComparingTo("250.00");
        assertThat(ex.gst()).isEqualByComparingTo("45.00");
        assertThat(ex.gross()).isEqualByComparingTo("295.00");
    }

    @Test
    void theMaximumAndMinimumHoldThePercentageFeeBeforeGstIsSplit() {
        FeeTerms capped = percent(1000, "50", "300", GstTreatment.EXCLUSIVE, 1800);

        FeeBreakdown high = FeeCalculator.calculate(capped, new BigDecimal("10000"), RoundingMode.HALF_UP);
        FeeBreakdown low = FeeCalculator.calculate(capped, new BigDecimal("100"), RoundingMode.HALF_UP);
        FeeBreakdown middle = FeeCalculator.calculate(capped, new BigDecimal("2000"), RoundingMode.HALF_UP);

        assertThat(high.stated()).isEqualByComparingTo("300.00");
        assertThat(high.gst()).isEqualByComparingTo("54.00");
        assertThat(low.stated()).isEqualByComparingTo("50.00");
        assertThat(low.gross()).isEqualByComparingTo("59.00");
        assertThat(middle.stated()).isEqualByComparingTo("200.00");
    }

    @Test
    void roundingModeDecidesTheHalfPaisaEdge() {
        // 0.5% of 10.01 = 0.05005
        FeeTerms terms = percent(50, null, null, GstTreatment.NOT_APPLICABLE, null);
        BigDecimal base = new BigDecimal("10.01");

        assertThat(FeeCalculator.calculate(terms, base, RoundingMode.HALF_UP).stated()).isEqualByComparingTo("0.05");
        assertThat(FeeCalculator.calculate(terms, base, RoundingMode.UP).stated()).isEqualByComparingTo("0.06");
        assertThat(FeeCalculator.calculate(terms, base, RoundingMode.DOWN).stated()).isEqualByComparingTo("0.05");
        // 0.5% of 10.10 = 0.0505 exactly on the half
        assertThat(FeeCalculator.calculate(terms, new BigDecimal("10.10"), RoundingMode.HALF_UP).stated()).isEqualByComparingTo("0.05");
        assertThat(FeeCalculator.calculate(terms, new BigDecimal("10.30"), RoundingMode.HALF_EVEN).stated()).isEqualByComparingTo("0.05");
        assertThat(FeeCalculator.calculate(terms, new BigDecimal("10.30"), RoundingMode.HALF_UP).stated()).isEqualByComparingTo("0.05");
    }

    @Test
    void gstSplitAlwaysAddsUpToTheGross() {
        for (String amount : new String[] {"0.01", "1.00", "99.99", "1234.56", "100000.00"}) {
            for (GstTreatment treatment : GstTreatment.values()) {
                GstSplit split = FeeCalculator.splitGst(new BigDecimal(amount), treatment, treatment == GstTreatment.NOT_APPLICABLE ? null : 1800,
                        RoundingMode.HALF_UP);
                assertThat(split.net().add(split.gst())).isEqualByComparingTo(split.gross());
            }
        }
    }

    @Test
    void aPercentageFeeNeedsABaseAboveZero() {
        FeeTerms terms = percent(100, null, null, GstTreatment.NOT_APPLICABLE, null);

        assertThatThrownBy(() -> FeeCalculator.calculate(terms, BigDecimal.ZERO, RoundingMode.HALF_UP)).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> FeeCalculator.calculate(terms, null, RoundingMode.HALF_UP)).isInstanceOf(FranchiseException.class);
    }
}
