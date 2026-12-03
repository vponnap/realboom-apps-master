package com.rider.rideservice.location.dto;

/**
 * A ride's last relayed driver position, as cached in Redis by {@code RideLastLocationStore}.
 *
 * @param lat         latitude
 * @param lng         longitude
 * @param heading     heading in degrees, null when the app sent none
 * @param timestampMs when it was relayed, epoch milliseconds
 * @param driverId    the driver who sent it; a position of any other driver (the ride was reassigned) is not the car's
 */
public record RideLastLocation(Double lat, Double lng, Double heading, Long timestampMs, String driverId) {
}
