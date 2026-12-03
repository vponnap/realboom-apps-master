package com.railcab.franchise.domain.deal;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * One version of the deal between a franchise and an agent for one application. It applies to events posted on or after
 * {@code effectiveFrom} and until the next version starts; it is never changed after it was announced.
 *
 * @param rateBp               the agent's commission rate in basis points (1500 = 15%)
 * @param minimumPayoutAmount  smallest payout the agent may request
 * @param payoutFeeAmount      fee deducted from a payout (0 = none)
 * @param payoutCycle          how often earnings are paid out
 * @param noticeDays           the notice period that applied when this version was announced
 */
public record AgentDeal(String id, String tenantId, String franchiseId, String applicationCode, String agentUserId, int dealVersion,
                        int rateBp, BigDecimal minimumPayoutAmount, BigDecimal payoutFeeAmount, PayoutCycle payoutCycle, String currency,
                        LocalDate effectiveFrom, int noticeDays, String announcedBy, Instant announcedAt) {
}
