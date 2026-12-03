package com.railcab.config.setting;

import java.math.BigDecimal;
import java.util.regex.Pattern;

/** Keys and limits of the driver search radius settings (docs/CITY_SERVICE_AREA_RADIUS_AND_FARES.md, 7.3). */
public final class SearchRadiusConstants {

    /** Radius steps tried in order, JSON array of km. */
    public static final String SEARCH_RADII_KEY = "dispatch.searchRadiiKm";
    /** Radius steps per vehicle type, JSON object of vehicle type to such an array. */
    public static final String SEARCH_RADII_BY_VEHICLE_TYPE_KEY = "dispatch.searchRadiiKmByVehicleType";

    public static final int MIN_STEPS = 1;
    public static final int MAX_STEPS = 6;
    public static final BigDecimal MIN_STEP_KM = new BigDecimal("0.5");
    public static final BigDecimal MAX_STEP_KM = new BigDecimal("50");

    /** Shape of a vehicle type code used as a key, e.g. BIKE, AUTO, SUV, SEDAN_XL. */
    public static final Pattern VEHICLE_TYPE = Pattern.compile("^[A-Z][A-Z0-9_]{0,31}$");

    private SearchRadiusConstants() {
    }
}
