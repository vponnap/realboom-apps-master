package com.rider.rideservice.service;

import com.rider.rideservice.client.dto.PricingEstimateResponse;

import java.math.BigDecimal;

/**
 * Result of {@link RideFareQuoter#quote}: Pricing's full answer (null when Pricing was unavailable), the estimated fare
 * taken from it (null then too, not yet rounded to {@code Money.SCALE}) and the route distance (null when Location had
 * no route or was unavailable).
 */
public record RideFareQuote(PricingEstimateResponse estimate, BigDecimal estimatedFare, Double distanceKm) {

    /** A quote with neither a fare nor a distance. */
    public static RideFareQuote none() {
        return new RideFareQuote(null, null, null);
    }

    /** Whether Pricing returned a fare. */
    public boolean hasFare() {
        return estimatedFare != null;
    }
}
