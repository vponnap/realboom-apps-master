package com.rider.rideservice.client;

/** Wire constants for calls to Rider_LocationService. */
public final class LocationClientConstants {

    /** Internal route lookup, relative to the location base URL. */
    public static final String ROUTE_PATH = "/internal/location/route";

    /** Latest position of one driver in the caller's organization, relative to the location base URL. */
    public static final String DRIVER_POSITION_PATH = "/internal/location/drivers/{driverId}/position";

    private LocationClientConstants() {
    }
}
