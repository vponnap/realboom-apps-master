package com.railcab.wallet.application.view;

import com.railcab.wallet.common.money.MoneyAmount;
import java.util.List;

/**
 * An agent's float and earnings.
 *
 * @param userId            agent
 * @param floatAccountId    AGENT_FLOAT account id, or null
 * @param floatBalance      float balance (negative when the agent uses the credit limit)
 * @param creditLimit       credit limit
 * @param available         float balance plus credit limit
 * @param earningsAccountId AGENT_EARNINGS account id, or null
 * @param earningsBalance   earned commission
 * @param status            float account status (ACTIVE when there is no account yet)
 * @param floatPerApp       per-app totals of the float
 * @param earningsPerApp    per-app totals of the earnings
 */
public record AgentSummary(String userId, String floatAccountId, MoneyAmount floatBalance, MoneyAmount creditLimit,
                           MoneyAmount available, String earningsAccountId, MoneyAmount earningsBalance, String status,
                           List<AppTotals> floatPerApp, List<AppTotals> earningsPerApp) {
}
