package com.rider.driverearningsservice.earnings.dto;

import com.rider.driverearningsservice.shared.money.Money;

/** Ported field shape from Rider_BookingsAPI's DriverTripTodayResponse; {@code fareAmount} is {@code {code, value}}. */
public record DriverTripTodayResponse(String rideId, String status, Money fareAmount) {
}
