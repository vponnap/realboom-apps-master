package com.rider.onboardingservice.vehicletype.adapter.out;

/** Wire details of Rider_ConfigService's internal vehicle-type endpoint. */
public final class ConfigVehicleTypeConstants {

    /** Relative to the Config API root ({@code .../api/v1/config}). */
    public static final String PATH = "/internal/vehicle-types";
    public static final String PARAM_CITY = "cityCode";

    public static final String FIELD_RESPONSE_OBJECT = "responseObject";
    public static final String FIELD_CODE = "code";
    public static final String FIELD_NAME = "name";
    public static final String FIELD_CAPACITY = "passengerCapacity";
    public static final String FIELD_ACTIVE = "active";
    public static final String FIELD_AVAILABLE_IN_CITY = "availableInCity";

    /** Resilience name of the Config downstream for this lookup. */
    public static final String CALLER_NAME = "config-vehicle-types";

    private ConfigVehicleTypeConstants() {
    }
}
