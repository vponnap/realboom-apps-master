package com.rider.rideservice.client.dto;


import com.rider.rideservice.shared.Money;
import java.math.BigDecimal;

/**
 * Field names match Rider_PricingService's QuoteVerifyResponse exactly (after unwrapping
 * ResponseEnvelope) — {@link #lockedFare()} and {@link #reason()} are derived convenience
 * accessors for the existing call sites, not JSON properties.
 */
public record PricingQuoteVerifyResponse(boolean valid, Double distanceKm, Money fareAmount,
                                          Double surgeMultiplier, String message) {
    public BigDecimal lockedFare() {
        return Money.valueOf(fareAmount);
    }

    public String reason() {
        return message;
    }
}
