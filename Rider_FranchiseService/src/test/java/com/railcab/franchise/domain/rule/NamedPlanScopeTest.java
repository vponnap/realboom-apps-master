package com.railcab.franchise.domain.rule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.location.LocationType;
import com.railcab.franchise.domain.named.NamedPlan;
import com.railcab.franchise.domain.named.NamedPlanCodes;
import com.railcab.franchise.domain.named.NamedPlanKind;
import com.railcab.franchise.domain.named.PlanLinks;

/** The PLAN scope of a named plan, the code made from a plan name, the links of a franchise and where a linked plan sits in the precedence. */
class NamedPlanScopeTest {

    @Test
    void aPlanScopeNeedsACodeAndAVerticalAndNothingElseAndIsKeptUpperCase() {
        RuleScope scope = RuleScope.ofPlan(" gold_1 ", "matrimony");

        assertThat(scope.level()).isEqualTo(ScopeLevel.PLAN);
        assertThat(scope.planCode()).isEqualTo("GOLD_1");
        assertThat(scope.vertical()).isEqualTo("MATRIMONY");
        assertThat(scope.franchiseId()).isEmpty();
        assertThatThrownBy(() -> RuleScope.ofPlan("GOLD", null)).isInstanceOf(FranchiseException.class).hasMessageContaining("plan code and a vertical");
        assertThatThrownBy(() -> RuleScope.ofPlan(null, "MATRIMONY")).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> new RuleScope(ScopeLevel.PLAN, "f1", null, "MATRIMONY", null, null, "GOLD")).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> new RuleScope(ScopeLevel.PLAN, null, "HYD", "MATRIMONY", null, null, "GOLD")).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> new RuleScope(ScopeLevel.PLAN, null, null, "MATRIMONY", LocationType.CITY, null, "GOLD"))
                .isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> RuleScope.ofPlan("GOLD PLAN", "MATRIMONY")).isInstanceOf(FranchiseException.class).hasMessageContaining("underscores");
        assertThatThrownBy(() -> RuleScope.ofPlan("_GOLD", "MATRIMONY")).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> RuleScope.ofPlan("G".repeat(61), "MATRIMONY")).isInstanceOf(FranchiseException.class);
    }

    @Test
    void everyOtherLevelHasNoPlanCode() {
        assertThat(RuleScope.ofVertical("RIDE").planCode()).isEmpty();
        assertThat(RuleScope.ofPlaceType(LocationType.CITY, "IN", "RIDE").planCode()).isEmpty();
        assertThatThrownBy(() -> new RuleScope(ScopeLevel.VERTICAL, null, null, "RIDE", null, null, "GOLD")).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> new RuleScope(ScopeLevel.FRANCHISE, "f1", null, "RIDE", null, null, "GOLD")).isInstanceOf(FranchiseException.class);
    }

    @Test
    void theLinkedPlanSitsRightAfterTheFranchiseOwnScopesAndBeforeTheCity() {
        RuleScope plan = RuleScope.ofPlan("GOLD", "RIDE");

        assertThat(RuleScope.withLinkedPlan(RuleScope.precedence("f1", "HYD", "RIDE"), plan)).containsExactly(RuleScope.ofFranchise("f1", "RIDE"),
                RuleScope.ofFranchise("f1", null), plan, RuleScope.ofCity("HYD", "RIDE"), RuleScope.ofVertical("RIDE"), RuleScope.platform());
        assertThat(RuleScope.withLinkedPlan(RuleScope.precedence(null, null, "RIDE"), plan))
                .as("no franchise scope: the plan comes first").containsExactly(plan, RuleScope.ofVertical("RIDE"), RuleScope.platform());
        List<RuleScope> plain = RuleScope.precedence("f1", null, "RIDE");
        assertThat(RuleScope.withLinkedPlan(plain, null)).isSameAs(plain);
    }

    @Test
    void aCodeIsMadeFromTheNameUnlessOneIsGiven() {
        assertThat(NamedPlanCodes.codeOf(null, "Gold commission")).isEqualTo("GOLD_COMMISSION");
        assertThat(NamedPlanCodes.codeOf("", "  Agent 15% / platform 10%  ")).isEqualTo("AGENT_15_PLATFORM_10");
        assertThat(NamedPlanCodes.codeOf(" gold ", "ignored")).isEqualTo("GOLD");
        assertThat(NamedPlanCodes.codeOf(null, "a".repeat(59) + " bcd")).hasSize(59).doesNotEndWith("_");
        assertThatThrownBy(() -> NamedPlanCodes.codeOf(null, "%%%")).isInstanceOf(FranchiseException.class).hasMessageContaining("letters or digits");
        assertThatThrownBy(() -> NamedPlanCodes.codeOf(null, null)).isInstanceOf(FranchiseException.class);
    }

    @Test
    void linksKeepUpperCaseCodesAndBlankMeansNone() {
        PlanLinks links = new PlanLinks(" fee ", "", null);

        assertThat(links.code(NamedPlanKind.FEE_SCHEDULE)).isEqualTo("FEE");
        assertThat(links.code(NamedPlanKind.COMMISSION_PLAN)).isNull();
        assertThat(links.code(NamedPlanKind.REFERRAL_PLAN)).isNull();
        assertThat(links.isEmpty()).isFalse();
        assertThat(new PlanLinks(" ", null, "").isEmpty()).isTrue();
        assertThat(PlanLinks.NONE.isEmpty()).isTrue();
    }

    @Test
    void aNamedPlanNeedsItsPartsAndTrimsItsName() {
        NamedPlan plan = new NamedPlan("p1", "org", NamedPlanKind.COMMISSION_PLAN, "GOLD", "  Gold  ", "RIDE", 0);

        assertThat(plan.name()).isEqualTo("Gold");
        assertThat(plan.withName("Gold 2").name()).isEqualTo("Gold 2");
        assertThatThrownBy(() -> new NamedPlan("p1", "org", NamedPlanKind.COMMISSION_PLAN, "GOLD", " ", "RIDE", 0)).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> new NamedPlan("p1", "org", NamedPlanKind.COMMISSION_PLAN, "", "Gold", "RIDE", 0)).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> new NamedPlan("p1", "org", null, "GOLD", "Gold", "RIDE", 0)).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> new NamedPlan("p1", "org", NamedPlanKind.COMMISSION_PLAN, "GOLD", "Gold", " ", 0)).isInstanceOf(FranchiseException.class);
    }
}
