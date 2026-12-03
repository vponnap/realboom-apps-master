package com.rider.customerservice.client.dto;

import com.rider.customerservice.shared.money.Money;

/** Body of POST /grants on Rider_WalletService. The amount is {@code {code, value}}. */
public record WalletGrantRequest(String userId, String appCode, Money amount, String reason, String referenceType,
                                 String referenceId) {
}
