package com.rider.rideservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;

/**
 * Body for POST /rides/{rideId}/assign-driver — called by the Dispatch service.
 *
 * @param driverId         the matched driver
 * @param pickupDistanceKm how far the driver is from the pickup (km), optional; when present the long-pickup fee is
 *                         asked from Pricing
 */
public record AssignDriverRequest(@NotBlank String driverId, @PositiveOrZero Double pickupDistanceKm) {
}
