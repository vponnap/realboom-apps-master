package com.rider.pricingservice.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

/**
 * Body of {@code POST /api/v1/internal/pricing/long-pickup-fee} (called by Rider_RideService when a driver accepts).
 *
 * @param cityCode         the ride's city (null = the organization/global settings)
 * @param vehicleType      vehicle type of the ride (informational; the fee does not depend on it today)
 * @param pickupDistanceKm the accepted driver's distance to the pickup, km
 */
public record LongPickupFeeRequest(
        String cityCode,
        String vehicleType,
        @NotNull @DecimalMin(value = "0.0", message = "pickupDistanceKm must be non-negative") Double pickupDistanceKm) {
}
