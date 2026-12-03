package com.rider.driverearningsservice.earnings.dto;

import com.rider.driverearningsservice.shared.money.Money;

/** Ported field shape from Rider_BookingsAPI's DriverPaymentResponse (rideId/amount/createdAt); {@code amount} is {@code {code, value}}. */
public record DriverPaymentResponse(String id, String rideId, Money amount, String createdAt) {
}
