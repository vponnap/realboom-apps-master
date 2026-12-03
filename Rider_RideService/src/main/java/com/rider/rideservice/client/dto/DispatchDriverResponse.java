package com.rider.rideservice.client.dto;

/**
 * Wire shape of Dispatch's {@code GET /drivers/{driverId}} response body (after unwrapping
 * {@link ResponseEnvelope}), trimmed to the fields {@link DriverSummary} needs. Field names
 * match Rider_DispatchService's own {@code driver.dto.DriverResponse} exactly
 * (id, name, phoneNumber, vehicleType, vehicleNumber, vehicleModel, profileImageUrl) — extra
 * fields on that side (email, city, licenseNumber, status, isDriverOnline, lastActiveAt, ...)
 * are simply ignored by Jackson on deserialization.
 */
public record DispatchDriverResponse(
        String id,
        String name,
        String phoneNumber,
        String vehicleType,
        String vehicleNumber,
        String vehicleModel,
        String profileImageUrl
) {
}
