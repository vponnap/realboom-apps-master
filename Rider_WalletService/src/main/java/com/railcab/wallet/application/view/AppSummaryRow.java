package com.railcab.wallet.application.view;

import com.railcab.wallet.common.money.MoneyAmount;

/**
 * Per-app report row.
 *
 * @param appCode    app
 * @param issued     issued credits
 * @param purchased  purchased credits
 * @param consumed   consumed credits
 * @param refunded   refunded credits
 * @param commission commission
 */
public record AppSummaryRow(String appCode, MoneyAmount issued, MoneyAmount purchased, MoneyAmount consumed,
                            MoneyAmount refunded, MoneyAmount commission) {
}
