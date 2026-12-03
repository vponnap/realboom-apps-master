package com.railcab.franchise.application;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.rule.RuleScope;

/** Fees, referral plans and payout rules never carry an event type, at any level: only commission plans do. */
class RuleInputsEventTypeTest {

    @Test
    void aScopeNarrowedToAnEventIsRefusedForEveryOtherKindOfRule() {
        assertThatThrownBy(() -> RuleInputs.rejectPlaceTypeScope(RuleScope.ofCity("VJW", "RIDE").withEventType("RIDE_COMPLETED")))
                .isInstanceOf(FranchiseException.class).hasMessageContaining("event type");
        assertThatThrownBy(() -> RuleInputs.rejectPlaceTypeScope(RuleScope.ofEventType("RIDE_COMPLETED", "RIDE")))
                .isInstanceOf(FranchiseException.class);
        assertThatCode(() -> RuleInputs.rejectPlaceTypeScope(RuleScope.ofCity("VJW", "RIDE"))).doesNotThrowAnyException();
    }
}
