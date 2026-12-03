package com.rider.customerservice.invoice.dto;

import com.rider.customerservice.shared.money.Money;

/**
 * Ported field shape from Rider_BookingsAPI's booking/dto/InvoiceResponse.java, rebuilt from
 * Rider_RideService's RideResponse + this service's own CustomerEntity instead of the
 * monolith's TripHistory/RideRequest/Driver reads. Two accepted narrower spots versus the
 * monolith: {@code distanceKm} and {@code tipAmount} have no home on RideResponse at all (same
 * gap already documented for the customer app's own RideResponse-backed models), so both are
 * always 0; {@code completedAt} likewise doesn't exist on RideResponse, so it's always null
 * (tripDate — RideResponse's createdAt — is the only timestamp available here).
 */
public record InvoiceResponse(
        String invoiceNumber,
        String rideId,
        String status,
        String tripDate,
        String completedAt,
        String customerName,
        String customerPhone,
        String driverName,
        String vehicleType,
        String vehicleNumber,
        String vehicleModel,
        String pickupLocation,
        String dropLocation,
        double distanceKm,
        Money fareAmount,
        Money tipAmount,
        Money totalAmount,
        String paymentMethod,
        String paymentStatus
) {
}
