package com.railcab.wallet.application.view;

import com.railcab.wallet.common.money.MoneyAmount;

/**
 * Per-app system position in the overview.
 *
 * @param appCode    app
 * @param issued     credits issued by the platform from this app (net of reversals)
 * @param purchased  credits bought with money in this app (net of reversals)
 * @param consumed   credits consumed in this app (net of reversals, before refunds)
 * @param refunded   credits refunded by this app
 * @param commission agent commission arising in this app (net of reversals)
 * @param expired    credits expired (always zero in v1)
 */
public record OverviewAppRow(String appCode, MoneyAmount issued, MoneyAmount purchased, MoneyAmount consumed,
                             MoneyAmount refunded, MoneyAmount commission, MoneyAmount expired) {
}
