package com.railcab.franchise.domain.rule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.location.LocationType;

/** Commission plans per event type at every scope (D10): which scopes may carry an event type and where its rows sit in the precedence. */
class RuleScopeEventTypeTest {

    private static final String RIDE = "BESTRIDE_RIDER_APP";
    private static final String SUB = "DRIVER_SUBSCRIPTION";

    @Test
    void franchiseNamedPlanCityAndPlaceTypeScopesMayNameAnEventType() {
        assertThat(RuleScope.ofFranchise("f1", RIDE).withEventType(" driver_subscription ").eventType()).isEqualTo(SUB);
        assertThat(RuleScope.ofPlan("GOLD", RIDE).withEventType(SUB).eventType()).isEqualTo(SUB);
        assertThat(RuleScope.ofCity("VJW", RIDE).withEventType(SUB).eventType()).isEqualTo(SUB);
        assertThat(RuleScope.ofPlaceType(LocationType.CITY, "IN", RIDE).withEventType(SUB).eventType()).isEqualTo(SUB);
        assertThat(RuleScope.ofEventType(SUB, RIDE).level()).isEqualTo(ScopeLevel.EVENT_TYPE_VERTICAL);
    }

    @Test
    void aBlankEventTypeLeavesTheScopeAsItIs() {
        RuleScope city = RuleScope.ofCity("VJW", RIDE);
        assertThat(city.withEventType(null)).isSameAs(city);
        assertThat(city.withEventType("  ")).isSameAs(city);
    }

    @Test
    void verticalPlatformAndAScopeWithoutAVerticalNeverCarryOne() {
        assertThatThrownBy(() -> new RuleScope(ScopeLevel.VERTICAL, null, null, RIDE, null, null, null, SUB))
                .isInstanceOf(FranchiseException.class).hasMessageContaining("VERTICAL");
        assertThatThrownBy(() -> new RuleScope(ScopeLevel.PLATFORM, null, null, null, null, null, null, SUB))
                .isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> RuleScope.ofFranchise("f1", null).withEventType(SUB)).isInstanceOf(FranchiseException.class)
                .hasMessageContaining("needs a vertical");
        assertThatThrownBy(() -> new RuleScope(ScopeLevel.EVENT_TYPE_VERTICAL, null, null, RIDE, null, null, null, null))
                .isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> RuleScope.ofCity("VJW", RIDE).withEventType("bad-code")).isInstanceOf(FranchiseException.class);
    }

    @Test
    void onlyScopesWithAVerticalAndNoEventTypeYetCanBeNarrowed() {
        assertThat(RuleScope.ofPlan("GOLD", RIDE).narrowable()).isTrue();
        assertThat(RuleScope.ofFranchise("f1", null).narrowable()).isFalse();
        assertThat(RuleScope.ofVertical(RIDE).narrowable()).isFalse();
        assertThat(RuleScope.ofEventType(SUB, RIDE).narrowable()).isFalse();
        assertThat(RuleScope.ofCity("VJW", RIDE).withEventType(SUB).narrowable()).isFalse();
    }

    @Test
    void atEachLevelTheEventRowComesRightBeforeTheRowWithoutOneAndTheLevelsKeepTheirOrder() {
        List<RuleScope> scopes = RuleScope.precedence("f1", "VJW", RIDE, LocationType.CITY, "IN", SUB);

        assertThat(scopes).containsExactly(
                RuleScope.ofFranchise("f1", RIDE).withEventType(SUB),
                RuleScope.ofFranchise("f1", RIDE),
                RuleScope.ofFranchise("f1", null),
                RuleScope.ofCity("VJW", RIDE).withEventType(SUB),
                RuleScope.ofCity("VJW", RIDE),
                RuleScope.ofPlaceType(LocationType.CITY, "IN", RIDE).withEventType(SUB),
                RuleScope.ofPlaceType(LocationType.CITY, "IN", RIDE),
                RuleScope.ofPlaceType(LocationType.CITY, null, RIDE).withEventType(SUB),
                RuleScope.ofPlaceType(LocationType.CITY, null, RIDE),
                RuleScope.ofEventType(SUB, RIDE),
                RuleScope.ofVertical(RIDE),
                RuleScope.platform());
    }

    @Test
    void withoutAnEventTypeThePrecedenceIsExactlyTheOldOne() {
        assertThat(RuleScope.precedence("f1", "VJW", RIDE, null, null, null)).isEqualTo(RuleScope.precedence("f1", "VJW", RIDE));
        assertThat(RuleScope.precedence("f1", "VJW", RIDE, null, null, " ")).isEqualTo(RuleScope.precedence("f1", "VJW", RIDE));
    }

    @Test
    void anEventTypeWithoutAVerticalAddsNothing() {
        assertThat(RuleScope.precedence("f1", "VJW", null, null, null, SUB))
                .containsExactly(RuleScope.ofFranchise("f1", null), RuleScope.platform());
    }

    @Test
    void theLinkedNamedPlansEventRowComesRightBeforeTheNamedPlanAfterTheFranchiseScopes() {
        List<RuleScope> scopes = RuleScope.withLinkedPlan(RuleScope.precedence("f1", "VJW", RIDE, null, null, SUB), RuleScope.ofPlan("GOLD", RIDE), SUB);

        assertThat(scopes.subList(0, 6)).containsExactly(
                RuleScope.ofFranchise("f1", RIDE).withEventType(SUB),
                RuleScope.ofFranchise("f1", RIDE),
                RuleScope.ofFranchise("f1", null),
                RuleScope.ofPlan("GOLD", RIDE).withEventType(SUB),
                RuleScope.ofPlan("GOLD", RIDE),
                RuleScope.ofCity("VJW", RIDE).withEventType(SUB));
        assertThat(RuleScope.withLinkedPlan(List.of(RuleScope.platform()), RuleScope.ofPlan("GOLD", RIDE), null))
                .containsExactly(RuleScope.ofPlan("GOLD", RIDE), RuleScope.platform());
        assertThat(RuleScope.withLinkedPlan(List.of(RuleScope.platform()), null, SUB)).containsExactly(RuleScope.platform());
    }
}
