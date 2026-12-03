package com.rider.pricingservice.dto;

import com.rider.pricingservice.shared.money.Money;

public record QuoteVerifyResponse(
        boolean valid,
        Double distanceKm,
        Money fareAmount,
        Double surgeMultiplier,
        String message,
        String cityCode,
        Money zonePickupFee,
        Money zoneDropFee,
        Money outsideAreaFee
) {
    /** Response without the city and fee lines. */
    public QuoteVerifyResponse(boolean valid, Double distanceKm, Money fareAmount, Double surgeMultiplier,
                               String message) {
        this(valid, distanceKm, fareAmount, surgeMultiplier, message, null, null, null, null);
    }
}
