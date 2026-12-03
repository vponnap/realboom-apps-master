package com.railcab.wallet.application.view;

import com.railcab.wallet.common.money.MoneyAmount;

/**
 * One cell of the inter-app settlement matrix: credits from {@code sourceAppCode} consumed in
 * {@code consumingAppCode} (net of refunds).
 *
 * @param sourceAppCode    app the lot came from
 * @param consumingAppCode app that consumed it
 * @param amount           amount
 */
public record SettlementCell(String sourceAppCode, String consumingAppCode, MoneyAmount amount) {
}
