package com.railcab.franchise.domain.wallet;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The wallet allocation of a franchise: twice its fee by default, shared equally over its agent places, never more than that. */
class AgentWalletPolicyTest {

    @Test
    void givesTwiceTheFeeByDefaultSharedEquallyOverThePlaces() {
        AgentWalletPolicy policy = AgentWalletPolicy.DEFAULT;

        assertThat(policy.total(new BigDecimal("100000"))).isEqualByComparingTo("200000.00");
        assertThat(policy.perAgent(new BigDecimal("100000"), 25)).isEqualByComparingTo("8000.00");
        assertThat(policy.perAgent(new BigDecimal("555"), 558)).isEqualByComparingTo("1.98");
    }

    @Test
    void roundsEachShareDownSoTheSharesNeverExceedTheAllocation() {
        BigDecimal share = AgentWalletPolicy.DEFAULT.perAgent(new BigDecimal("100000"), 3);

        assertThat(share).isEqualByComparingTo("66666.66");
        assertThat(share.multiply(BigDecimal.valueOf(3))).isLessThanOrEqualTo(new BigDecimal("200000.00"));
        assertThat(share.scale()).isEqualTo(2);
    }

    @Test
    void givesNothingWithoutAFeeOrPlacesAndAnotherMultiplierChangesTheAllocation() {
        AgentWalletPolicy policy = AgentWalletPolicy.DEFAULT;
        assertThat(policy.total(null)).isZero();
        assertThat(policy.total(BigDecimal.ZERO)).isZero();
        assertThat(policy.total(new BigDecimal("-5"))).isZero();
        assertThat(policy.perAgent(new BigDecimal("100"), 0)).isZero();
        assertThat(policy.perAgent(new BigDecimal("100"), -1)).isZero();

        assertThat(new AgentWalletPolicy(new BigDecimal("1.5")).total(new BigDecimal("101"))).isEqualByComparingTo("151.50");
        assertThat(new AgentWalletPolicy(BigDecimal.ZERO).perAgent(new BigDecimal("100"), 2)).isZero();
    }

    @Test
    void refusesAMissingOrNegativeMultiplier() {
        assertThatThrownBy(() -> new AgentWalletPolicy(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AgentWalletPolicy(new BigDecimal("-1"))).isInstanceOf(IllegalArgumentException.class);
    }
}
