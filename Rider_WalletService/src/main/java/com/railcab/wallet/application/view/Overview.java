package com.railcab.wallet.application.view;

import com.railcab.wallet.common.money.MoneyAmount;
import java.util.List;

/**
 * System position.
 *
 * @param customerOutstanding   sum of CUSTOMER_WALLET balances
 * @param customerHeld          sum of CUSTOMER_HELD balances
 * @param agentFloatOutstanding sum of AGENT_FLOAT balances
 * @param agentEarningsOwed     sum of AGENT_EARNINGS balances
 * @param totalLiability        the four above and the drivers' earnings added up
 * @param customerCount         number of customer wallets
 * @param agentCount            number of agent floats
 * @param perApp                per-app position
 * @param lastReconciliation    latest reconciliation run, or null
 * @param driverEarningsOwed    sum of DRIVER_EARNINGS balances (what drivers may be paid out)
 * @param driverDuesOwed        sum of DRIVER_DUES balances (what drivers owe the platform for cash rides; not a liability)
 */
public record Overview(MoneyAmount customerOutstanding, MoneyAmount customerHeld, MoneyAmount agentFloatOutstanding,
                       MoneyAmount agentEarningsOwed, MoneyAmount totalLiability, long customerCount, long agentCount,
                       List<OverviewAppRow> perApp, ReconciliationRunView lastReconciliation,
                       MoneyAmount driverEarningsOwed, MoneyAmount driverDuesOwed) {
}
