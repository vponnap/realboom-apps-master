package com.rider.paymentservice.wallet.client;

import com.rider.paymentservice.shared.money.Money;
/** Body of {@code POST /internal/purchases} on Rider_WalletService; the amount travels as {@code {code, value}}. */
record WalletPurchaseRequest(String userId, String appCode, Money amount, String paymentId) {
}
