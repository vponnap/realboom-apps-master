package com.rider.onboardingservice.vehicletype.application;

/** Fixed values of the vehicle-type options of the onboarding forms. Per-deployment values live in the properties. */
public final class VehicleTypeOptionsConstants {

    /** {@code SchemaField.optionsSource} value: the options are the organization's active vehicle types from Config. */
    public static final String OPTIONS_SOURCE_VEHICLE_TYPES = "CONFIG_VEHICLE_TYPES";

    /**
     * Key of the driver form's vehicle-type field. A DRIVER form's SELECT field with this key and no options source of its
     * own (a form published before the source existed, or re-saved by an editor that does not know it) is served the
     * same way.
     */
    public static final String VEHICLE_TYPE_FIELD_KEY = "vehicleType";

    /** Onboarding type whose {@link #VEHICLE_TYPE_FIELD_KEY} field follows the catalogue without an explicit source. */
    public static final String DRIVER_TYPE = "DRIVER";

    /** Answer key holding the applicant's city code, when the form asks for one; narrows the types to that city. */
    public static final String CITY_ANSWER_KEY = "cityCode";

    /** A city code as Config stores it (letters, digits, '_' and '-', at most 20). */
    public static final String CITY_CODE_REGEX = "^[A-Za-z0-9_\\-]{1,20}$";

    /** Most (organization, city) lists kept in memory at once; the least recently used is dropped. */
    public static final int MAX_CACHED_LISTS = 500;

    /** Problem reported on submit for a vehicle type that is not (or no longer) available. */
    public static final String MSG_NOT_AVAILABLE = "is not an available vehicle type";
    /** Refusal of a city code that is not well formed. */
    public static final String MSG_CITY_INVALID = "city must be a city code (letters, digits, '_' or '-', at most 20)";
    /** 503 answer when Config cannot be reached and no list was ever loaded for the organization. */
    public static final String MSG_UNAVAILABLE =
            "Vehicle types cannot be loaded right now. Please try again in a few minutes.";

    private VehicleTypeOptionsConstants() {
    }
}
