package com.rider.rideservice.client.dto;

/**
 * A driver's latest position as Rider_LocationService holds it ({@code GET /internal/location/drivers/{id}/position}).
 *
 * @param driverId    the driver
 * @param lat         latitude
 * @param lng         longitude
 * @param timestampMs when the ping was taken, epoch milliseconds
 */
public record DriverPosition(String driverId, Double lat, Double lng, Long timestampMs) {
}
