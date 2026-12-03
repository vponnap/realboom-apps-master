package com.railcab.wallet.application.view;

import com.railcab.wallet.common.money.MoneyAmount;

/**
 * A customer linked to an agent, with lifetime aggregates.
 *
 * @param customerUserId      customer
 * @param linkId              link id
 * @param appCode             app where the link was made
 * @param source              link source
 * @param linkedAt            link time
 * @param totalLoadedByAgent  credits this agent loaded into the customer (POSTED loads)
 * @param totalConsumed       credits the customer consumed in any app, net of refunds and reversals
 * @param commissionGenerated commission this agent earned from the customer (POSTED)
 * @param currentBalance      the customer's wallet balance
 */
public record AgentCustomer(String customerUserId, String linkId, String appCode, String source, String linkedAt,
                            MoneyAmount totalLoadedByAgent, MoneyAmount totalConsumed, MoneyAmount commissionGenerated,
                            MoneyAmount currentBalance) {
}
