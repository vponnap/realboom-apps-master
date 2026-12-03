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
import com.railcab.franchise.domain.fee.FeeValueType;
import com.railcab.franchise.domain.fee.GstTreatment;
import com.railcab.franchise.domain.rule.RuleScope;

/** Golden cases for plans with fixed lines, caps, conditional cashback and fixed referral rates; the all-percentage 84.75 case stays in CommissionCalculatorTest. */
class CommissionCalculatorMixedTest {

    private static final LocalDate FROM = LocalDate.parse("2026-01-01");

    private static CommissionPlan plan(GstTreatment gst, Integer gstBp, CashbackCondition cashback, PlanLine... lines) {
        return new CommissionPlan("p1", "org", RuleScope.ofVertical("RIDE"), 1, FROM, null, gstBp, gst, RoundingMode.HALF_UP, CommissionParty.OWNER, cashback,
                CommissionParty.PLATFORM, null, null, List.of(lines));
    }

    private static CommissionPlan mixed(String platformMax) {
        return plan(GstTreatment.NOT_APPLICABLE, null, CashbackCondition.ALWAYS, PlanLine.fixed(CommissionParty.MEMBER_CASHBACK, new BigDecimal("20")),
                new PlanLine(CommissionParty.PLATFORM, 1000, null, platformMax == null ? null : new BigDecimal(platformMax)),
                new PlanLine(CommissionParty.CUSTOMER_POOL, 500), new PlanLine(CommissionParty.OWNER, 8500));
    }

    @Test
    void aFixedLineIsTakenFirstAndThePercentagesShareWhatIsLeft() {
        CommissionBreakdown result = CommissionCalculator.calculate(mixed(null), new BigDecimal("100"), false, 0);

        assertThat(result.amountOf(CommissionParty.MEMBER_CASHBACK)).isEqualByComparingTo("20.00");
        assertThat(result.amountOf(CommissionParty.PLATFORM)).isEqualByComparingTo("8.00");
        assertThat(result.amountOf(CommissionParty.CUSTOMER_POOL)).isEqualByComparingTo("4.00");
        assertThat(result.amountOf(CommissionParty.OWNER)).isEqualByComparingTo("68.00");
        assertThat(result.allocatedTotal()).isEqualByComparingTo(result.base());
    }

    @Test
    void fixedLinesLargerThanTheBaseAreRefused() {
        assertThatThrownBy(() -> CommissionCalculator.calculate(mixed(null), new BigDecimal("15"), false, 0)).isInstanceOf(FranchiseException.class)
                .hasMessageContaining("fixed lines");
    }

    @Test
    void aMaximumHoldsAPercentageLineAndTheOwnerGetsTheDifference() {
        CommissionBreakdown result = CommissionCalculator.calculate(mixed("5"), new BigDecimal("100"), false, 0);

        assertThat(result.amountOf(CommissionParty.PLATFORM)).isEqualByComparingTo("5.00");
        assertThat(result.amountOf(CommissionParty.OWNER)).isEqualByComparingTo("71.00");
        assertThat(result.allocatedTotal()).isEqualByComparingTo(result.base());
    }

    @Test
    void aMinimumRaisesAPercentageLine() {
        CommissionPlan plan = plan(GstTreatment.NOT_APPLICABLE, null, CashbackCondition.ALWAYS,
                new PlanLine(CommissionParty.PLATFORM, 100, new BigDecimal("3"), null), new PlanLine(CommissionParty.OWNER, 9900));

        CommissionBreakdown result = CommissionCalculator.calculate(plan, new BigDecimal("100"), false, 0);

        assertThat(result.amountOf(CommissionParty.PLATFORM)).isEqualByComparingTo("3.00");
        assertThat(result.amountOf(CommissionParty.OWNER)).isEqualByComparingTo("97.00");
    }

    @Test
    void aNegativeRemainderFromCapsIsRefused() {
        CommissionPlan plan = plan(GstTreatment.NOT_APPLICABLE, null, CashbackCondition.ALWAYS,
                new PlanLine(CommissionParty.PLATFORM, 100, new BigDecimal("500"), null), new PlanLine(CommissionParty.OWNER, 9900));

        assertThatThrownBy(() -> CommissionCalculator.calculate(plan, new BigDecimal("100"), false, 0)).isInstanceOf(FranchiseException.class);
    }

    @Test
    void anInactiveLineTakesNothingAndIsNotPartOfTheSum() {
        CommissionPlan plan = plan(GstTreatment.NOT_APPLICABLE, null, CashbackCondition.ALWAYS,
                new PlanLine(CommissionParty.PLATFORM, FeeValueType.PERCENTAGE, 2000, null, null, null, false),
                new PlanLine(CommissionParty.CUSTOMER_POOL, 500), new PlanLine(CommissionParty.OWNER, 9500));

        CommissionBreakdown result = CommissionCalculator.calculate(plan, new BigDecimal("100"), false, 0);

        assertThat(result.allocations()).extracting(CommissionBreakdown.Allocation::party).doesNotContain(CommissionParty.PLATFORM);
        assertThat(result.amountOf(CommissionParty.OWNER)).isEqualByComparingTo("95.00");
    }

    @Test
    void theSameMixedPlanWithInclusiveGstSharesTheNetAndBooksGstApart() {
        CommissionPlan plan = plan(GstTreatment.INCLUSIVE, 1800, CashbackCondition.ALWAYS, PlanLine.fixed(CommissionParty.MEMBER_CASHBACK, new BigDecimal("10")),
                new PlanLine(CommissionParty.PLATFORM, 1000), new PlanLine(CommissionParty.OWNER, 9000));

        CommissionBreakdown result = CommissionCalculator.calculate(plan, new BigDecimal("100"), false, 0);

        assertThat(result.gst()).isEqualByComparingTo("15.25");
        assertThat(result.base()).isEqualByComparingTo("84.75");
        assertThat(result.amountOf(CommissionParty.PLATFORM)).isEqualByComparingTo("7.48");
        assertThat(result.amountOf(CommissionParty.OWNER)).isEqualByComparingTo("67.27");
        assertThat(result.allocatedTotal()).isEqualByComparingTo("84.75");
    }

    @Test
    void unearnedCashbackGoesToThePlansUnearnedParty() {
        CommissionPlan plan = plan(GstTreatment.INCLUSIVE, 1800, CashbackCondition.ACTIVE_DAY, new PlanLine(CommissionParty.MEMBER_CASHBACK, 5000),
                new PlanLine(CommissionParty.CUSTOMER_POOL, 500), new PlanLine(CommissionParty.PLATFORM, 1000), new PlanLine(CommissionParty.OWNER, 3500));

        CommissionBreakdown earned = CommissionCalculator.calculate(plan, new BigDecimal("100"), false, ReferralRate.NONE, true);
        CommissionBreakdown unearned = CommissionCalculator.calculate(plan, new BigDecimal("100"), false, ReferralRate.NONE, false);

        assertThat(earned.amountOf(CommissionParty.MEMBER_CASHBACK)).isEqualByComparingTo("42.38");
        assertThat(unearned.amountOf(CommissionParty.MEMBER_CASHBACK)).isEqualByComparingTo("0");
        assertThat(unearned.amountOf(CommissionParty.PLATFORM)).isEqualByComparingTo("50.86");
        assertThat(unearned.allocatedTotal()).isEqualByComparingTo("84.75");
    }

    @Test
    void unearnedCashbackCreatesTheUnearnedPartyWhenThePlanHasNoLineForIt() {
        CommissionPlan plan = new CommissionPlan("p1", "org", RuleScope.ofVertical("RIDE"), 1, FROM, null, null, GstTreatment.NOT_APPLICABLE, RoundingMode.HALF_UP,
                CommissionParty.OWNER, CashbackCondition.ACTIVE_DAY, CommissionParty.PLATFORM, null, null,
                List.of(new PlanLine(CommissionParty.MEMBER_CASHBACK, 4000), new PlanLine(CommissionParty.OWNER, 6000)));

        CommissionBreakdown unearned = CommissionCalculator.calculate(plan, new BigDecimal("100"), false, ReferralRate.NONE, false);

        assertThat(unearned.amountOf(CommissionParty.PLATFORM)).isEqualByComparingTo("40.00");
        assertThat(unearned.amountOf(CommissionParty.MEMBER_CASHBACK)).isEqualByComparingTo("0");
    }

    @Test
    void unconditionalCashbackIsKeptEvenWhenTheCallerSaysNotEarned() {
        CommissionPlan plan = plan(GstTreatment.NOT_APPLICABLE, null, CashbackCondition.ALWAYS, new PlanLine(CommissionParty.MEMBER_CASHBACK, 4000),
                new PlanLine(CommissionParty.OWNER, 6000));

        assertThat(CommissionCalculator.calculate(plan, new BigDecimal("100"), false, ReferralRate.NONE, false).amountOf(CommissionParty.MEMBER_CASHBACK))
                .isEqualByComparingTo("40.00");
    }

    @Test
    void aFixedReferralIsCarvedOutOfTheOwnerAndNeverMoreThanTheOwnerHas() {
        CommissionPlan plan = plan(GstTreatment.NOT_APPLICABLE, null, CashbackCondition.ALWAYS, new PlanLine(CommissionParty.PLATFORM, 9000),
                new PlanLine(CommissionParty.OWNER, 1000));
        ReferralRate ten = new ReferralRate(FeeValueType.FIXED, 0, new BigDecimal("4"), null, null);
        ReferralRate tooMuch = new ReferralRate(FeeValueType.FIXED, 0, new BigDecimal("50"), null, null);

        CommissionBreakdown some = CommissionCalculator.calculate(plan, new BigDecimal("100"), true, ten, true);
        CommissionBreakdown all = CommissionCalculator.calculate(plan, new BigDecimal("100"), true, tooMuch, true);
        CommissionBreakdown noReferrer = CommissionCalculator.calculate(plan, new BigDecimal("100"), false, ten, true);

        assertThat(some.amountOf(CommissionParty.REFERRER)).isEqualByComparingTo("4.00");
        assertThat(some.amountOf(CommissionParty.OWNER)).isEqualByComparingTo("6.00");
        assertThat(all.amountOf(CommissionParty.REFERRER)).isEqualByComparingTo("10.00");
        assertThat(all.amountOf(CommissionParty.OWNER)).isEqualByComparingTo("0.00");
        assertThat(noReferrer.amountOf(CommissionParty.OWNER)).isEqualByComparingTo("10.00");
        assertThat(some.allocatedTotal()).isEqualByComparingTo(some.base());
    }

    @Test
    void aPercentageReferralIsHeldToItsRange() {
        CommissionPlan plan = plan(GstTreatment.NOT_APPLICABLE, null, CashbackCondition.ALWAYS, new PlanLine(CommissionParty.PLATFORM, 5000),
                new PlanLine(CommissionParty.OWNER, 5000));
        ReferralRate capped = new ReferralRate(FeeValueType.PERCENTAGE, 2000, null, null, new BigDecimal("5"));
        ReferralRate floored = new ReferralRate(FeeValueType.PERCENTAGE, 100, null, new BigDecimal("3"), null);

        assertThat(CommissionCalculator.calculate(plan, new BigDecimal("100"), true, capped, true).amountOf(CommissionParty.REFERRER)).isEqualByComparingTo("5.00");
        assertThat(CommissionCalculator.calculate(plan, new BigDecimal("100"), true, floored, true).amountOf(CommissionParty.REFERRER)).isEqualByComparingTo("3.00");
    }

    @Test
    void referralRatesAreChecked() {
        assertThat(ReferralRate.NONE.isZero()).isTrue();
        assertThat(ReferralRate.percentage(10).isZero()).isFalse();
        assertThatThrownBy(() -> new ReferralRate(null, 0, null, null, null)).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> new ReferralRate(FeeValueType.FIXED, 0, null, null, null)).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> new ReferralRate(FeeValueType.FIXED, 5, new BigDecimal("1"), null, null)).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> new ReferralRate(FeeValueType.PERCENTAGE, 10001, null, null, null)).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> new ReferralRate(FeeValueType.PERCENTAGE, 5, new BigDecimal("1"), null, null)).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> new ReferralRate(FeeValueType.PERCENTAGE, 5, null, new BigDecimal("9"), new BigDecimal("2"))).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> CommissionCalculator.calculate(mixed(null), new BigDecimal("100"), false, 10001)).isInstanceOf(FranchiseException.class);
    }
}
