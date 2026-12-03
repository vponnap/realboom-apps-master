package com.rider.paymentservice.client.dto;

import com.rider.paymentservice.shared.money.Money;
import java.math.BigDecimal;

/**
 * How a finished ride's fare divided, as Rider_RideService fixed it once on the ride
 * ({@code GET /api/v1/internal/rides/{rideId}/split}). {@code planId}/{@code planVersion} are null for the fixed fee.
 */
public record RideSplitResponse(String rideId, Money fare, Money platformFee, Money driverShare,
                                String planId, Integer planVersion) {
}
