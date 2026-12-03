package com.railcab.wallet.application.view;

import com.railcab.wallet.common.money.MoneyAmount;

/**
 * What an agent or franchise may withdraw (contract {@code PayoutBalance}).
 *
 * @param ownerType AGENT or FRANCHISE
 * @param ownerId   the agent's user id or the franchise id
 * @param settled   the payable earnings (money that arrived)
 * @param pending   earnings of sales whose money has not arrived yet (not payable)
 * @param reserved  payouts asked for and not yet paid from the earnings
 * @param available what a new payout may ask for: settled less reserved
 */
public record PayoutBalanceView(String ownerType, String ownerId, MoneyAmount settled, MoneyAmount pending, MoneyAmount reserved,
                                MoneyAmount available) {
}
