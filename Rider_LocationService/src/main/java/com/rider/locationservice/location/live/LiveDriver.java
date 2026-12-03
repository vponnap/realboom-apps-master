package com.rider.locationservice.location.live;

/**
 * One online driver on the live map. Position only: availability, vehicle type and name belong to
 * other services and are not known here.
 *
 * @param lastSeenMs epoch milliseconds of the driver's last position report
 */
public record LiveDriver(String driverId, double latitude, double longitude, long lastSeenMs) {
}
