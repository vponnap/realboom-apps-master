package com.rider.dispatchservice.shared.constants;

/** Fixed values of vehicle-type codes. */
public final class VehicleTypeConstants {

    private VehicleTypeConstants() {
    }

    /** Shape of a vehicle-type code, the same Rider_ConfigService enforces on its catalogue (2 to 30 characters). */
    public static final String CODE_REGEX = "[A-Z][A-Z0-9_]{1,29}";

    /** Separator between the words of a code. */
    public static final String WORD_SEPARATOR = "_";
}
