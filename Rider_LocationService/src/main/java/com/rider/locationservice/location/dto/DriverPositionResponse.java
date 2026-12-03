package com.rider.locationservice.location.dto;

/**
 * One driver's latest stored (filtered) position, for a backend service: Rider_RideService checks how far the driver is
 * from the pickup or drop point and shows the car on the public trip-tracking page.
 *
 * @param driverId    the driver
 * @param lat         latitude of the last accepted ping
 * @param lng         longitude of the last accepted ping
 * @param timestampMs when that ping was taken (epoch milliseconds, as sent by the driver app), so the caller can judge
 *                    how fresh it is
 */
public record DriverPositionResponse(String driverId, double lat, double lng, long timestampMs) {

    /** The same position as the end-user read returns it, in the field names of the internal API. */
    public static DriverPositionResponse from(DriverLocationResponse location) {
        return new DriverPositionResponse(location.getDriverId(), location.getLatitude(), location.getLongitude(),
                location.getTimestampMs());
    }
}
