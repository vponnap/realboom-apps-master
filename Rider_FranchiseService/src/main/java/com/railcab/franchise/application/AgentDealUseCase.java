package com.railcab.franchise.application;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.railcab.franchise.domain.commission.LedgerEntry;
import com.railcab.franchise.domain.deal.AgentDeal;
import com.railcab.franchise.domain.deal.AgentDealSettings;
import com.railcab.franchise.domain.deal.PayoutCycle;

/**
 * The agent deal: the commission rate and payout terms a franchise owner agrees with an agent. A change starts in the future (after the
 * notice period) and never touches earnings already accrued.
 */
public interface AgentDealUseCase {

    /**
     * What the owner sets. Everything but the rate may be null: the start day defaults to today for a first deal and to today plus the
     * notice period for a change; payout terms default to the settings (a change keeps the settings' defaults, not the old values).
     * {@code currency} is the currency the payout amounts were given in (null: the application's); it must be the application's.
     */
    record SetCommand(String franchiseId, String applicationCode, String agentUserId, Integer rateBp, LocalDate effectiveFrom,
                      BigDecimal minimumPayoutAmount, BigDecimal payoutFeeAmount, PayoutCycle payoutCycle, String currency) {

        /** Payout amounts given without a currency: they are in the application's currency. */
        public SetCommand(String franchiseId, String applicationCode, String agentUserId, Integer rateBp, LocalDate effectiveFrom,
                          BigDecimal minimumPayoutAmount, BigDecimal payoutFeeAmount, PayoutCycle payoutCycle) {
            this(franchiseId, applicationCode, agentUserId, rateBp, effectiveFrom, minimumPayoutAmount, payoutFeeAmount, payoutCycle, null);
        }
    }

    /** One agent's deal for one application: the version in effect today, the announced changes and the history (earliest first). */
    record DealSheet(String franchiseId, String applicationCode, String agentUserId, AgentDeal current, List<AgentDeal> upcoming,
                     List<AgentDeal> history) {
    }

    /** The signed-in agent's own view: every deal, the platform rules, and their latest earnings with the plan each came from. */
    record MyDeals(List<DealSheet> deals, AgentDealSettings rules, List<LedgerEntry> recentEarnings) {
    }

    /**
     * Sets the deal (a new version). Replaces a version that has not started yet.
     *
     * @throws com.railcab.franchise.domain.FranchiseException NOT_FOUND when the caller does not own the franchise or the person is not its agent
     *         for the application; INVALID when the rate is outside the platform bounds, the amounts are negative or the start is too early
     */
    DealSheet set(String tenantId, String callerUserId, SetCommand command);

    /** The deal as the franchise owner sees it. */
    DealSheet read(String tenantId, String callerUserId, String franchiseId, String applicationCode, String agentUserId);

    /** The signed-in agent's own deals (never anybody else's). */
    MyDeals mine(String tenantId, String agentUserId);
}
