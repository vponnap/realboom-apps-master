package com.rider.rideservice.client.dto;


import com.rider.rideservice.shared.Money;
/** Body of POST /ride-settlements on Rider_WalletService. Amounts are {code, value} (money stage 3). */
public record WalletRideSettlementRequest(String payerUserId, String payeeUserId, String appCode, Money amount,
                                          Money platformFee, String referenceType, String referenceId,
                                          String description) {
}
