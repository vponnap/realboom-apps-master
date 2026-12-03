package com.railcab.franchise.domain.wallet;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * How much wallet money a franchise's agents get: the franchise is given {@code multiplier} times its fee for an application
 * (twice by default), shared equally between that application's agent places. Each agent's share is rounded down to the paisa,
 * so the shares never add up to more than the allocation.
 *
 * @param multiplier how many times the fee a franchise is given; zero turns the allocation off
 */
public record AgentWalletPolicy(BigDecimal multiplier) {

    /** The default policy: twice the fee. */
    public static final AgentWalletPolicy DEFAULT = new AgentWalletPolicy(AgentWalletConstants.DEFAULT_MULTIPLIER);

    public AgentWalletPolicy {
        if (multiplier == null || multiplier.signum() < 0) {
            throw new IllegalArgumentException("The agent wallet multiplier must be zero or more");
        }
    }

    /** The franchise's allocation for one application: the fee times the multiplier (zero without a fee). */
    public BigDecimal total(BigDecimal fee) {
        if (fee == null || fee.signum() <= 0) {
            return BigDecimal.ZERO.setScale(AgentWalletConstants.MONEY_SCALE);
        }
        return fee.multiply(multiplier).setScale(AgentWalletConstants.MONEY_SCALE, RoundingMode.HALF_UP);
    }

    /** One agent's share: the allocation divided equally between the agent places, rounded down (zero without places). */
    public BigDecimal perAgent(BigDecimal fee, int agentPlaces) {
        if (agentPlaces <= 0) {
            return BigDecimal.ZERO.setScale(AgentWalletConstants.MONEY_SCALE);
        }
        return total(fee).divide(BigDecimal.valueOf(agentPlaces), AgentWalletConstants.MONEY_SCALE, RoundingMode.DOWN);
    }
}
