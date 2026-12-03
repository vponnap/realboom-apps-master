package com.rider.dispatchservice.driver.dto;

/**
 * A driver's own UPI id for a backend service ({@code GET /api/v1/internal/drivers/{driverId}/upi-id}).
 *
 * @param driverId the driver
 * @param upiId    the UPI id as stored (lower-case), or null when the driver has none
 */
public record DriverUpiIdResponse(String driverId, String upiId) {
}
