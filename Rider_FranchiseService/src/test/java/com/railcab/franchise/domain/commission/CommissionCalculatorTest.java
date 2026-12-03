package com.railcab.franchise.domain.commission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.commission.CommissionPlan.PlanLine;

/** The golden cases of the spec (section 9): what 100 rupees paid by a ride or food member is shared into, to the paisa. */
class CommissionCalculatorTest {

    private static final LocalDate FROM = LocalDate.parse("2026-01-01");

    /** Default ride/food plan: cashback 50%, customer pool 5%, platform 10%, owner the rest (35%), GST 18% included. */
    private static CommissionPlan ridePlan(RoundingMode mode) {
        return new CommissionPlan("p1", "org", "RIDE", 1, FROM, null, new BigDecimal("0.18"), true, mode, CommissionParty.OWNER, List.of(
                new PlanLine(CommissionParty.MEMBER_CASHBACK, 5000), new PlanLine(CommissionParty.CUSTOMER_POOL, 500),
                new PlanLine(CommissionParty.PLATFORM, 1000), new PlanLine(CommissionParty.REFERRER, 0),
                new PlanLine(CommissionParty.OWNER, 3500)));
    }

    private static CommissionPlan plan(boolean inclusive, RoundingMode mode, PlanLine... lines) {
        return new CommissionPlan("p2", "org", "X", 1, FROM, null, new BigDecimal("0.18"), inclusive, mode, CommissionParty.OWNER, List.of(lines));
    }

    @Test
    void a100RupeePaymentWithGstIncludedIsSplitOn8475AndTheLinesAddUpExactly() {
        CommissionBreakdown result = CommissionCalculator.calculate(ridePlan(RoundingMode.HALF_UP), new BigDecimal("100"), false, 0);

        assertThat(result.gross()).isEqualByComparingTo("100.00");
        assertThat(result.base()).isEqualByComparingTo("84.75");
        assertThat(result.gst()).isEqualByComparingTo("15.25");
        assertThat(result.amountOf(CommissionParty.MEMBER_CASHBACK)).isEqualByComparingTo("42.38");
        assertThat(result.amountOf(CommissionParty.CUSTOMER_POOL)).isEqualByComparingTo("4.24");
        assertThat(result.amountOf(CommissionParty.PLATFORM)).isEqualByComparingTo("8.48");
        assertThat(result.amountOf(CommissionParty.REFERRER)).isEqualByComparingTo("0.00");
        // The spec table shows 29.66 for 3500 bp, but its own rule 1 (owner = base - the others) gives 29.65, which is what adds up.
        assertThat(result.amountOf(CommissionParty.OWNER)).isEqualByComparingTo("29.65");
        assertThat(result.allocatedTotal()).isEqualByComparingTo("84.75");
        assertThat(result.base().add(result.gst())).isEqualByComparingTo(result.gross());
    }

    @Test
    void aReferrerIsPaidOutOfTheOwnersShareOnly() {
        CommissionBreakdown result = CommissionCalculator.calculate(ridePlan(RoundingMode.HALF_UP), new BigDecimal("100"), true, 200);

        assertThat(result.amountOf(CommissionParty.REFERRER)).isEqualByComparingTo("1.70");
        assertThat(result.amountOf(CommissionParty.OWNER)).isEqualByComparingTo("27.95");
        assertThat(result.amountOf(CommissionParty.MEMBER_CASHBACK)).isEqualByComparingTo("42.38");
        assertThat(result.amountOf(CommissionParty.CUSTOMER_POOL)).isEqualByComparingTo("4.24");
        assertThat(result.amountOf(CommissionParty.PLATFORM)).isEqualByComparingTo("8.48");
        assertThat(result.allocatedTotal()).isEqualByComparingTo("84.75");
    }

    @Test
    void aReferrerWithAZeroReferralRateGetsNothingAndTheOwnerKeepsEverything() {
        CommissionBreakdown result = CommissionCalculator.calculate(ridePlan(RoundingMode.HALF_UP), new BigDecimal("100"), true, 0);

        assertThat(result.amountOf(CommissionParty.REFERRER)).isEqualByComparingTo("0");
        assertThat(result.amountOf(CommissionParty.OWNER)).isEqualByComparingTo("29.65");
    }

    @Test
    void aReferralRateWithoutAReferrerIsIgnored() {
        CommissionBreakdown result = CommissionCalculator.calculate(ridePlan(RoundingMode.HALF_UP), new BigDecimal("100"), false, 500);

        assertThat(result.amountOf(CommissionParty.REFERRER)).isEqualByComparingTo("0");
        assertThat(result.amountOf(CommissionParty.OWNER)).isEqualByComparingTo("29.65");
    }

    @Test
    void theReferrerNeverGetsMoreThanTheOwnersShare() {
        CommissionBreakdown result = CommissionCalculator.calculate(ridePlan(RoundingMode.HALF_UP), new BigDecimal("100"), true, 5000);

        assertThat(result.amountOf(CommissionParty.REFERRER)).isEqualByComparingTo("29.65");
        assertThat(result.amountOf(CommissionParty.OWNER)).isEqualByComparingTo("0.00");
        assertThat(result.allocatedTotal()).isEqualByComparingTo("84.75");
    }

    @Test
    void aReferrerIsAddedEvenWhenThePlanHasNoReferrerLine() {
        CommissionPlan noReferrerLine = plan(false, RoundingMode.HALF_UP, new PlanLine(CommissionParty.PLATFORM, 1000), new PlanLine(CommissionParty.OWNER, 9000));

        CommissionBreakdown result = CommissionCalculator.calculate(noReferrerLine, new BigDecimal("1000"), true, 100);

        assertThat(result.amountOf(CommissionParty.REFERRER)).isEqualByComparingTo("10.00");
        assertThat(result.amountOf(CommissionParty.OWNER)).isEqualByComparingTo("890.00");
        assertThat(result.allocatedTotal()).isEqualByComparingTo("1000.00");
    }

    @Test
    void theRoundingModeOfThePlanDecidesTheHalfPaisa() {
        PlanLine half = new PlanLine(CommissionParty.PLATFORM, 5000);
        PlanLine rest = new PlanLine(CommissionParty.OWNER, 5000);

        assertThat(CommissionCalculator.calculate(plan(false, RoundingMode.HALF_UP, half, rest), new BigDecimal("0.05"), false, 0)
                .amountOf(CommissionParty.PLATFORM)).isEqualByComparingTo("0.03");
        assertThat(CommissionCalculator.calculate(plan(false, RoundingMode.HALF_EVEN, half, rest), new BigDecimal("0.05"), false, 0)
                .amountOf(CommissionParty.PLATFORM)).isEqualByComparingTo("0.02");
        assertThat(CommissionCalculator.calculate(plan(false, RoundingMode.DOWN, half, rest), new BigDecimal("0.05"), false, 0)
                .amountOf(CommissionParty.PLATFORM)).isEqualByComparingTo("0.02");
        assertThat(CommissionCalculator.calculate(plan(false, RoundingMode.UP, half, rest), new BigDecimal("0.05"), false, 0)
                .amountOf(CommissionParty.PLATFORM)).isEqualByComparingTo("0.03");
    }

    @Test
    void whenGstIsNotIncludedTheWholeAmountIsSharedAndGstIsOnTop() {
        CommissionBreakdown result = CommissionCalculator.calculate(plan(false, RoundingMode.HALF_UP, new PlanLine(CommissionParty.PLATFORM, 1000),
                new PlanLine(CommissionParty.OWNER, 9000)), new BigDecimal("100"), false, 0);

        assertThat(result.base()).isEqualByComparingTo("100.00");
        assertThat(result.gst()).isEqualByComparingTo("18.00");
        assertThat(result.amountOf(CommissionParty.PLATFORM)).isEqualByComparingTo("10.00");
        assertThat(result.amountOf(CommissionParty.OWNER)).isEqualByComparingTo("90.00");
    }

    @Test
    void aMatrimonySuccessFeeGivesTheAgentTheirPercentageAndThePlatformTenPercent() {
        CommissionPlan matrimony = plan(false, RoundingMode.HALF_UP, new PlanLine(CommissionParty.AGENT, 1500), new PlanLine(CommissionParty.PLATFORM, 1000),
                new PlanLine(CommissionParty.OWNER, 7500));

        CommissionBreakdown result = CommissionCalculator.calculate(matrimony, new BigDecimal("10000"), false, 0);

        assertThat(result.amountOf(CommissionParty.AGENT)).isEqualByComparingTo("1500.00");
        assertThat(result.amountOf(CommissionParty.PLATFORM)).isEqualByComparingTo("1000.00");
        assertThat(result.amountOf(CommissionParty.OWNER)).isEqualByComparingTo("7500.00");
    }

    @Test
    void aLineIsHeldToItsMinimumAndMaximumAndTheOwnerAbsorbsTheDifference() {
        CommissionPlan limited = plan(false, RoundingMode.HALF_UP,
                new PlanLine(CommissionParty.PLATFORM, 1000, new BigDecimal("15.00"), null),
                new PlanLine(CommissionParty.AGENT, 5000, null, new BigDecimal("20.00")),
                new PlanLine(CommissionParty.OWNER, 4000));

        CommissionBreakdown result = CommissionCalculator.calculate(limited, new BigDecimal("100"), false, 0);

        assertThat(result.amountOf(CommissionParty.PLATFORM)).isEqualByComparingTo("15.00");
        assertThat(result.amountOf(CommissionParty.AGENT)).isEqualByComparingTo("20.00");
        assertThat(result.amountOf(CommissionParty.OWNER)).isEqualByComparingTo("65.00");
        assertThat(result.allocatedTotal()).isEqualByComparingTo("100.00");
    }

    @Test
    void whateverTheAmountTheLinesAddUpToTheBaseToThePaisa() {
        for (int paise = 1; paise <= 5000; paise++) {
            BigDecimal gross = BigDecimal.valueOf(paise, 2);
            for (RoundingMode mode : List.of(RoundingMode.HALF_UP, RoundingMode.HALF_EVEN, RoundingMode.DOWN)) {
                CommissionBreakdown result = CommissionCalculator.calculate(ridePlan(mode), gross, paise % 3 == 0, 137);
                assertThat(result.allocatedTotal()).as("%s %s", gross, mode).isEqualByComparingTo(result.base());
                assertThat(result.base().add(result.gst())).as("%s %s", gross, mode).isEqualByComparingTo(gross);
                assertThat(result.allocations()).allSatisfy(a -> assertThat(a.amount().signum()).isGreaterThanOrEqualTo(0));
            }
        }
    }

    @Test
    void anAmountOfZeroOrLessIsRefused() {
        assertThatThrownBy(() -> CommissionCalculator.calculate(ridePlan(RoundingMode.HALF_UP), BigDecimal.ZERO, false, 0))
                .isInstanceOf(FranchiseException.class).hasMessageContaining("above zero");
        assertThatThrownBy(() -> CommissionCalculator.calculate(ridePlan(RoundingMode.HALF_UP), new BigDecimal("-1"), false, 0))
                .isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> CommissionCalculator.calculate(ridePlan(RoundingMode.HALF_UP), null, false, 0))
                .isInstanceOf(FranchiseException.class);
    }

    @Test
    void aReferralRateOutsideZeroAndTenThousandIsRefused() {
        assertThatThrownBy(() -> CommissionCalculator.calculate(ridePlan(RoundingMode.HALF_UP), BigDecimal.TEN, true, -1))
                .isInstanceOf(FranchiseException.class).hasMessageContaining("referral rate");
        assertThatThrownBy(() -> CommissionCalculator.calculate(ridePlan(RoundingMode.HALF_UP), BigDecimal.TEN, true, 10_001))
                .isInstanceOf(FranchiseException.class);
    }

    @Test
    void linesThatTakeMoreThanTheAmountAreRefusedRatherThanLeavingTheOwnerNegative() {
        CommissionPlan greedy = plan(false, RoundingMode.HALF_UP, new PlanLine(CommissionParty.PLATFORM, 1000, new BigDecimal("500.00"), null),
                new PlanLine(CommissionParty.OWNER, 9000));

        assertThatThrownBy(() -> CommissionCalculator.calculate(greedy, new BigDecimal("100"), false, 0))
                .isInstanceOf(FranchiseException.class).hasMessageContaining("take more");
    }

    @Test
    void theBreakdownKnowsWhatEachPartyGotAndZeroForAPartyThePlanDoesNotHave() {
        CommissionBreakdown result = CommissionCalculator.calculate(ridePlan(RoundingMode.HALF_UP), new BigDecimal("100"), false, 0);

        assertThat(result.amountOf(CommissionParty.AGENT)).isEqualByComparingTo("0");
        assertThat(result.allocations()).extracting(CommissionBreakdown.Allocation::party).containsExactly(CommissionParty.MEMBER_CASHBACK,
                CommissionParty.CUSTOMER_POOL, CommissionParty.PLATFORM, CommissionParty.REFERRER, CommissionParty.OWNER);
    }
}
