package com.rider.customerservice.client.dto;

import com.rider.customerservice.shared.money.Money;

/**
 * Mirrors the fields this service needs from Rider_RideService's own
 * {@code com.rider.rideservice.dto.RideResponse} — {@code GET /rides/{rideId}} returns that
 * record's full shape directly, with no {status,object} envelope (unlike {@code GET
 * /rides/active}, see {@link RideServiceApiResponse}'s javadoc), so this DTO is deserialized
 * straight from the response body. Only the subset InvoiceService actually reads is declared
 * here; unknown JSON properties (id/finalFare/etc. this doesn't name, plus anything a future
 * RideResponse field adds) are ignored by Jackson's default configuration rather than failing
 * deserialization. The fares are {@code {code, value}} (a legacy bare number is read in the deployment currency).
 */
public record RideDetailResponse(
        String id,
        String status,
        String customerId,
        String driverId,
        RideDriverSummary driverSummary,
        String pickupAddress,
        String dropAddress,
        String vehicleType,
        Money estimatedFare,
        Money finalFare,
        String createdAt,
        String paymentMethod,
        String paymentStatus
) {
    /** Mirrors the subset of Rider_RideService's DriverSummary this needs. */
    public record RideDriverSummary(String name, String vehicleNumber, String vehicleModel) {
    }
}
