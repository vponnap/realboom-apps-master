package com.railcab.franchise.domain.deal;

import java.math.BigDecimal;

/**
 * Platform rules of agent deals (settings): the bounds every agent rate must stay within, the notice before a change starts, and the
 * payout terms used when the owner names none.
 */
public record AgentDealSettings(int minRateBp, int maxRateBp, int noticeDays, BigDecimal defaultMinimumPayout, BigDecimal defaultPayoutFee,
                                PayoutCycle defaultPayoutCycle) {
}
