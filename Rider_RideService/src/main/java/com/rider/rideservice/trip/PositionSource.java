package com.rider.rideservice.trip;

/** Where the position used by a trip check came from (lifecycle log field {@code positionSource}). */
public enum PositionSource {
    /** The driver's latest ping in Rider_LocationService. */
    LOCATION,
    /** The fix the driver app sent in the request body. */
    CLIENT,
    /** No fresh position was available. */
    NONE
}
