package com.rider.driverearningsservice.client.dto;

import com.rider.driverearningsservice.shared.money.Money;
import java.math.BigDecimal;

/**
 * Mirrors the subset of Rider_RideService's RideResponse this service needs from
 * GET /rides/history?driverId= — one row per ride. {@code finalFare} is the actual charged
 * amount (null until the ride completes); {@code estimatedFare} is used as a fallback for
 * rides that never got a final fare (e.g. still in progress, though those are filtered out
 * by status before earnings math runs). {@code driverShare} is the driver's part of the fare as fixed once on the ride
 * (null until it is fixed; shown in history to the ride's own driver only). Every amount is a {@link Money}
 * ({@code {code, value}}); a legacy bare number is still read, in the deployment currency.
 */
public record RideSummary(
        String id,
        String status,
        String driverId,
        Money estimatedFare,
        Money finalFare,
        String createdAt,
        Money driverShare
) {
    /** The amount charged for the ride: the final fare, else the estimate, else zero. */
    public BigDecimal chargedAmount() {
        if (finalFare != null) return finalFare.value();
        return estimatedFare != null ? estimatedFare.value() : BigDecimal.ZERO;
    }

    /** The charged amount with its currency; zero in {@code fallbackCurrency} when the ride has no fare. */
    public Money chargedMoney(String fallbackCurrency) {
        if (finalFare != null) return finalFare;
        return estimatedFare != null ? estimatedFare : Money.of(BigDecimal.ZERO, fallbackCurrency);
    }

    /** The driver's fixed share of the fare, or null while it is not fixed. */
    public BigDecimal driverShareAmount() {
        return Money.valueOf(driverShare);
    }
}
