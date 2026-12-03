package com.railcab.franchise.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.location.LocationType;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.domain.rule.ScopeLevel;

/** The commission plan request's scope with an event type at every level (D10). */
class CoreWebMapperEventTypeTest {

    private static final String RIDE = "BESTRIDE_RIDER_APP";

    @Test
    void anEventTypeNarrowsAFranchiseCityPlaceTypeOrNamedPlanScope() {
        assertThat(CoreWebMapper.scope("franchise", "f1", null, RIDE, null, null, null, null, "driver_subscription"))
                .isEqualTo(RuleScope.ofFranchise("f1", RIDE).withEventType("DRIVER_SUBSCRIPTION"));
        assertThat(CoreWebMapper.scope("CITY_VERTICAL", null, "vjw", RIDE, null, null, null, null, "RIDE_COMPLETED"))
                .isEqualTo(RuleScope.ofCity("VJW", RIDE).withEventType("RIDE_COMPLETED"));
        assertThat(CoreWebMapper.scope("PLACE_TYPE_VERTICAL", null, null, RIDE, "CITY", "in", null, null, "RIDE_COMPLETED"))
                .isEqualTo(RuleScope.ofPlaceType(LocationType.CITY, "IN", RIDE).withEventType("RIDE_COMPLETED"));
        RuleScope named = CoreWebMapper.scope("PLAN", null, null, RIDE, null, null, "GOLD", null, "DRIVER_SUBSCRIPTION");
        assertThat(named.planCode()).isEqualTo("GOLD");
        assertThat(named.eventType()).isEqualTo("DRIVER_SUBSCRIPTION");
    }

    @Test
    void theEventTypeLevelAndAScopeWithoutEventStayAsBefore() {
        assertThat(CoreWebMapper.scope("EVENT_TYPE_VERTICAL", null, null, RIDE, null, null, null, null, "DRIVER_SUBSCRIPTION"))
                .isEqualTo(RuleScope.ofEventType("DRIVER_SUBSCRIPTION", RIDE));
        assertThat(CoreWebMapper.scope("VERTICAL", null, null, RIDE, null, null, null, null, " ")).isEqualTo(RuleScope.ofVertical(RIDE));
        assertThat(CoreWebMapper.scope("CITY_VERTICAL", null, "VJW", RIDE, null, null, null, null, null).level()).isEqualTo(ScopeLevel.CITY_VERTICAL);
    }

    @Test
    void verticalAndPlatformScopesRefuseAnEventType() {
        assertThatThrownBy(() -> CoreWebMapper.scope("VERTICAL", null, null, RIDE, null, null, null, null, "RIDE_COMPLETED"))
                .isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> CoreWebMapper.scope("PLATFORM", null, null, null, null, null, null, null, "RIDE_COMPLETED"))
                .isInstanceOf(FranchiseException.class);
    }
}
