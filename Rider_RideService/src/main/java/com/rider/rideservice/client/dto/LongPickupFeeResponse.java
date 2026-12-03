package com.rider.rideservice.client.dto;


import com.rider.rideservice.shared.Money;
import java.math.BigDecimal;

/**
 * Pricing's answer to a long-pickup fee request (inside the {@code ResponseEnvelope}):
 * {@code fee = min(max(0, distance - freeKm) x perKmFee, maxFee when > 0)}; 0 when the feature is off.
 */
public record LongPickupFeeResponse(Money fee, BigDecimal freeKm, BigDecimal perKmFee, Money maxFee) {}
