package com.rider.rideservice.trip;

/**
 * Why a driver proceeds without a usable position (contract section 7.1). Stored on the ride and in the lifecycle log so
 * operations can review every override.
 */
public enum LocationOverrideReason {
    GPS_UNAVAILABLE,
    PICKUP_PIN_WRONG,
    DROP_PIN_WRONG,
    OTHER
}
