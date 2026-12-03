package com.rider.rideservice.model;

/** Fixed values of vehicle-type codes (the catalogue itself is owned by Rider_ConfigService). */
public final class VehicleTypeConstants {

    private VehicleTypeConstants() {
    }

    /** Shape of a vehicle-type code, the same Config enforces on the catalogue (upper-case, digits, underscores; 2 to 30 characters). */
    public static final String CODE_REGEX = "[A-Z][A-Z0-9_]{1,29}";

    /** Type a booking falls back to when the request names none. */
    public static final String DEFAULT_CODE = "CAB_ECONOMY";
}
