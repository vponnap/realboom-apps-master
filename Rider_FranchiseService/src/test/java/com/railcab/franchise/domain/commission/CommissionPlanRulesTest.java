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

/** The rules a commission plan enforces on itself: scope, GST, line types, sums, agent bounds. */
class CommissionPlanRulesTest {

    private static final LocalDate FROM = LocalDate.parse("2026-01-01");

    private static CommissionPlan plan(Integer gstBp, GstTreatment gst, Integer agentMin, Integer agentMax, CommissionParty remainder, PlanLine... lines) {
        return new CommissionPlan("p", "org", RuleScope.ofCity("BLR", "RIDE"), 2, FROM, null, gstBp, gst, RoundingMode.HALF_UP, remainder,
                CashbackCondition.ALWAYS, CommissionParty.PLATFORM, agentMin, agentMax, List.of(lines));
    }

    private static void invalid(Runnable create, String part) {
        assertThatThrownBy(create::run).isInstanceOf(FranchiseException.class).hasMessageContaining(part);
    }

    @Test
    void aPlanKeepsItsScopeAndExposesGstAsFractionAndFlag() {
        CommissionPlan plan = plan(1800, GstTreatment.INCLUSIVE, null, null, CommissionParty.OWNER, new PlanLine(CommissionParty.PLATFORM, 1000),
                new PlanLine(CommissionParty.OWNER, 9000));

        assertThat(plan.vertical()).isEqualTo("RIDE");
        assertThat(plan.scope()).isEqualTo(RuleScope.ofCity("BLR", "RIDE"));
        assertThat(plan.gstRate()).isEqualByComparingTo("0.18");
        assertThat(plan.gstInclusive()).isTrue();
        assertThat(plan.appliesOn(FROM)).isTrue();
        assertThat(plan.withPeriod(FROM, FROM.plusDays(5)).appliesOn(FROM.plusDays(6))).isFalse();
        assertThat(plan(null, GstTreatment.NOT_APPLICABLE, null, null, CommissionParty.OWNER, new PlanLine(CommissionParty.OWNER, 10000)).gstRate())
                .isEqualByComparingTo("0");
    }

    @Test
    void theLegacyConstructorMapsAFractionToBasisPointsAndZeroToNoGst() {
        CommissionPlan exclusive = new CommissionPlan("p", "org", "RIDE", 1, FROM, null, new BigDecimal("0.18"), false, RoundingMode.HALF_UP, CommissionParty.OWNER,
                List.of(new PlanLine(CommissionParty.OWNER, 10000)));
        CommissionPlan none = new CommissionPlan("p", "org", "RIDE", 1, FROM, null, BigDecimal.ZERO, true, RoundingMode.HALF_UP, CommissionParty.OWNER,
                List.of(new PlanLine(CommissionParty.OWNER, 10000)));

        assertThat(exclusive.gstRateBp()).isEqualTo(1800);
        assertThat(exclusive.gstTreatment()).isEqualTo(GstTreatment.EXCLUSIVE);
        assertThat(none.gstRateBp()).isNull();
        assertThat(none.gstTreatment()).isEqualTo(GstTreatment.NOT_APPLICABLE);
        invalid(() -> new CommissionPlan("p", "org", "RIDE", 1, FROM, null, new BigDecimal("-0.1"), true, RoundingMode.HALF_UP, CommissionParty.OWNER,
                List.of(new PlanLine(CommissionParty.OWNER, 10000))), "GST rate");
    }

    @Test
    void gstNeedsARateWhenItAppliesAndNoneWhenItDoesNot() {
        PlanLine owner = new PlanLine(CommissionParty.OWNER, 10000);
        invalid(() -> plan(null, GstTreatment.INCLUSIVE, null, null, CommissionParty.OWNER, owner), "GST needs a rate");
        invalid(() -> plan(0, GstTreatment.EXCLUSIVE, null, null, CommissionParty.OWNER, owner), "GST needs a rate");
        invalid(() -> plan(1800, GstTreatment.NOT_APPLICABLE, null, null, CommissionParty.OWNER, owner), "GST needs a rate");
        invalid(() -> plan(null, null, null, null, CommissionParty.OWNER, owner), "GST treatment");
    }

    @Test
    void theTaxPartyCannotBeALineARemainderOrTheUnearnedParty() {
        invalid(() -> plan(null, GstTreatment.NOT_APPLICABLE, null, null, CommissionParty.OWNER, new PlanLine(CommissionParty.TAX, 1000),
                new PlanLine(CommissionParty.OWNER, 9000)), "tax party");
        invalid(() -> plan(null, GstTreatment.NOT_APPLICABLE, null, null, CommissionParty.TAX, new PlanLine(CommissionParty.OWNER, 10000)), "tax party");
        invalid(() -> new CommissionPlan("p", "org", RuleScope.platform(), 1, FROM, null, null, GstTreatment.NOT_APPLICABLE, RoundingMode.HALF_UP,
                CommissionParty.OWNER, CashbackCondition.ALWAYS, CommissionParty.TAX, null, null, List.of(new PlanLine(CommissionParty.OWNER, 10000))), "tax party");
    }

    @Test
    void fixedAndPercentageLinesAreCheckedByTheirType() {
        PlanLine owner = new PlanLine(CommissionParty.OWNER, 9000);
        invalid(() -> plan(null, GstTreatment.NOT_APPLICABLE, null, null, CommissionParty.OWNER, owner,
                new PlanLine(CommissionParty.AGENT, FeeValueType.FIXED, 0, BigDecimal.ZERO, null, null, true), new PlanLine(CommissionParty.PLATFORM, 1000)), "fixed line");
        invalid(() -> plan(null, GstTreatment.NOT_APPLICABLE, null, null, CommissionParty.OWNER, owner,
                new PlanLine(CommissionParty.AGENT, FeeValueType.FIXED, 5, new BigDecimal("1"), null, null, true), new PlanLine(CommissionParty.PLATFORM, 1000)), "fixed line");
        invalid(() -> plan(null, GstTreatment.NOT_APPLICABLE, null, null, CommissionParty.OWNER, owner,
                new PlanLine(CommissionParty.AGENT, FeeValueType.FIXED, 0, new BigDecimal("1"), new BigDecimal("1"), null, true), new PlanLine(CommissionParty.PLATFORM, 1000)), "fixed line");
        invalid(() -> plan(null, GstTreatment.NOT_APPLICABLE, null, null, CommissionParty.OWNER, owner, PlanLine.fixed(CommissionParty.REFERRER, new BigDecimal("1")),
                new PlanLine(CommissionParty.PLATFORM, 1000)), "referral plan");
        invalid(() -> plan(null, GstTreatment.NOT_APPLICABLE, null, null, CommissionParty.OWNER, owner,
                new PlanLine(CommissionParty.PLATFORM, FeeValueType.PERCENTAGE, 1000, new BigDecimal("1"), null, null, true)), "percentage line");
        invalid(() -> plan(null, GstTreatment.NOT_APPLICABLE, null, null, CommissionParty.OWNER, owner, new PlanLine(CommissionParty.REFERRER, 5),
                new PlanLine(CommissionParty.PLATFORM, 1000)), "must be 0");
        invalid(() -> plan(null, GstTreatment.NOT_APPLICABLE, null, null, CommissionParty.OWNER, owner,
                new PlanLine(CommissionParty.PLATFORM, 1000, new BigDecimal("9"), new BigDecimal("2"))), "minimum");
        invalid(() -> plan(null, GstTreatment.NOT_APPLICABLE, null, null, CommissionParty.OWNER, owner,
                new PlanLine(CommissionParty.PLATFORM, 1000, new BigDecimal("-1"), null)), "minimum");
        invalid(() -> plan(null, GstTreatment.NOT_APPLICABLE, null, null, CommissionParty.OWNER, owner, new PlanLine(CommissionParty.PLATFORM, 1000),
                new PlanLine(CommissionParty.PLATFORM, 0)), "once");
        invalid(() -> plan(null, GstTreatment.NOT_APPLICABLE, null, null, CommissionParty.OWNER, owner, new PlanLine(null, 1000)), "once");
    }

    @Test
    void thePercentageLinesMustAddUpAndTheRemainderNeedsAnActivePercentageLine() {
        invalid(() -> plan(null, GstTreatment.NOT_APPLICABLE, null, null, CommissionParty.OWNER, new PlanLine(CommissionParty.PLATFORM, 1000),
                new PlanLine(CommissionParty.OWNER, 8999)), "add up");
        invalid(() -> plan(null, GstTreatment.NOT_APPLICABLE, null, null, CommissionParty.OWNER, new PlanLine(CommissionParty.PLATFORM, 10000)), "remainder party");
        invalid(() -> plan(null, GstTreatment.NOT_APPLICABLE, null, null, CommissionParty.OWNER, new PlanLine(CommissionParty.PLATFORM, 10000),
                PlanLine.fixed(CommissionParty.OWNER, new BigDecimal("5"))), "remainder party");
        invalid(() -> plan(null, GstTreatment.NOT_APPLICABLE, null, null, CommissionParty.OWNER, new PlanLine(CommissionParty.PLATFORM, 10000),
                new PlanLine(CommissionParty.OWNER, FeeValueType.PERCENTAGE, 0, null, null, null, false)), "remainder party");
        // a fixed line does not count toward the 10000 and an inactive percentage line is ignored
        plan(null, GstTreatment.NOT_APPLICABLE, null, null, CommissionParty.OWNER, PlanLine.fixed(CommissionParty.AGENT, new BigDecimal("5")),
                new PlanLine(CommissionParty.PLATFORM, FeeValueType.PERCENTAGE, 4000, null, null, null, false), new PlanLine(CommissionParty.OWNER, 10000));
    }

    @Test
    void theAgentSharePercentageMustStayInsideItsBounds() {
        PlanLine owner = new PlanLine(CommissionParty.OWNER, 8500);
        plan(null, GstTreatment.NOT_APPLICABLE, 1000, 2000, CommissionParty.OWNER, owner, new PlanLine(CommissionParty.AGENT, 1500));
        invalid(() -> plan(null, GstTreatment.NOT_APPLICABLE, 1000, 2000, CommissionParty.OWNER, new PlanLine(CommissionParty.OWNER, 9500),
                new PlanLine(CommissionParty.AGENT, 500)), "outside the allowed range");
        invalid(() -> plan(null, GstTreatment.NOT_APPLICABLE, 1000, 2000, CommissionParty.OWNER, new PlanLine(CommissionParty.OWNER, 7500),
                new PlanLine(CommissionParty.AGENT, 2500)), "outside the allowed range");
        invalid(() -> plan(null, GstTreatment.NOT_APPLICABLE, 2000, 1000, CommissionParty.OWNER, owner, new PlanLine(CommissionParty.AGENT, 1500)), "bounds");
        invalid(() -> plan(null, GstTreatment.NOT_APPLICABLE, -1, 1000, CommissionParty.OWNER, owner, new PlanLine(CommissionParty.AGENT, 1500)), "bounds");
        invalid(() -> plan(null, GstTreatment.NOT_APPLICABLE, 0, 10001, CommissionParty.OWNER, owner, new PlanLine(CommissionParty.AGENT, 1500)), "bounds");
    }

    @Test
    void basicFieldsAreRequired() {
        PlanLine owner = new PlanLine(CommissionParty.OWNER, 10000);
        invalid(() -> new CommissionPlan(" ", "org", RuleScope.platform(), 1, FROM, null, null, GstTreatment.NOT_APPLICABLE, RoundingMode.HALF_UP, CommissionParty.OWNER,
                CashbackCondition.ALWAYS, CommissionParty.PLATFORM, null, null, List.of(owner)), "id and a scope");
        invalid(() -> new CommissionPlan("p", "org", RuleScope.platform(), 0, FROM, null, null, GstTreatment.NOT_APPLICABLE, RoundingMode.HALF_UP, CommissionParty.OWNER,
                CashbackCondition.ALWAYS, CommissionParty.PLATFORM, null, null, List.of(owner)), "version");
        invalid(() -> new CommissionPlan("p", "org", RuleScope.platform(), 1, null, null, null, GstTreatment.NOT_APPLICABLE, RoundingMode.HALF_UP, CommissionParty.OWNER,
                CashbackCondition.ALWAYS, CommissionParty.PLATFORM, null, null, List.of(owner)), "start on a day");
        invalid(() -> new CommissionPlan("p", "org", RuleScope.platform(), 1, FROM, FROM.minusDays(1), null, GstTreatment.NOT_APPLICABLE, RoundingMode.HALF_UP,
                CommissionParty.OWNER, CashbackCondition.ALWAYS, CommissionParty.PLATFORM, null, null, List.of(owner)), "start on a day");
        invalid(() -> new CommissionPlan("p", "org", RuleScope.platform(), 1, FROM, null, null, GstTreatment.NOT_APPLICABLE, RoundingMode.UNNECESSARY, CommissionParty.OWNER,
                CashbackCondition.ALWAYS, CommissionParty.PLATFORM, null, null, List.of(owner)), "rounding mode");
        invalid(() -> new CommissionPlan("p", "org", RuleScope.platform(), 1, FROM, null, null, GstTreatment.NOT_APPLICABLE, RoundingMode.HALF_UP, CommissionParty.OWNER,
                null, CommissionParty.PLATFORM, null, null, List.of(owner)), "cashback condition");
    }
}
