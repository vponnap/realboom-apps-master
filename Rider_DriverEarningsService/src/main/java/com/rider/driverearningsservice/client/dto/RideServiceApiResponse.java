package com.rider.driverearningsservice.client.dto;

/**
 * Mirrors Rider_RideService's own {@code shared.dto.ResponseObject} envelope
 * ({@code {status, object, errorMsg}}) — {@code GET /rides/history} wraps its body in this
 * shape (unlike {@code GET /rides/{rideId}}, which returns RideResponse directly). Kept as
 * this service's own local copy per the platform's no-shared-contracts convention.
 */
public record RideServiceApiResponse<T>(boolean status, T object, String errorMsg) {
}
