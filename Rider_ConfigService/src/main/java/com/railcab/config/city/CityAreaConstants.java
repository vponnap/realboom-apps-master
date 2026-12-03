package com.railcab.config.city;

import java.math.BigDecimal;
import java.util.List;

/** Fixed rules of a city's service area (docs/CITY_SERVICE_AREA_RADIUS_AND_FARES.md, section 7.1). */
public final class CityAreaConstants {

    public static final BigDecimal MIN_LAT = new BigDecimal("-90");
    public static final BigDecimal MAX_LAT = new BigDecimal("90");
    public static final BigDecimal MIN_LNG = new BigDecimal("-180");
    public static final BigDecimal MAX_LNG = new BigDecimal("180");
    public static final BigDecimal MIN_RADIUS_KM = new BigDecimal("0.5");
    public static final BigDecimal MAX_RADIUS_KM = new BigDecimal("200");
    /** Stored scale of centre coordinates (numeric(9,6)) and of the radius (numeric(6,2)). */
    public static final int COORDINATE_SCALE = 6;
    public static final int RADIUS_SCALE = 2;

    public static final int MIN_BOUNDARY_POINTS = 3;
    public static final int MAX_BOUNDARY_POINTS = 500;
    /** Vertices used when a centre + radius circle is compared with other areas. */
    public static final int CIRCLE_POLYGON_POINTS = 32;
    public static final int MAX_LOCATION_ID_LENGTH = 64;

    /**
     * City-dependent settings returned by {@code GET /serviceability}: every key of section 7.3 plus the radius
     * steps, the night window and the cancellation fee. Keys the catalog does not define are left out.
     */
    public static final List<String> SERVICEABILITY_SETTING_KEYS = List.of(
            "dispatch.searchRadiiKm",
            "dispatch.searchRadiiKmByVehicleType",
            "dispatch.maxPickupDistanceKm",
            "dispatch.restrictToCityDrivers",
            "dispatch.maxPickupEtaMinutes",
            "dispatch.avgPickupSpeedKmph",
            "dispatch.airportQueue.enabled",
            "geo.nearbyDisplayRadiusKm",
            "ride.serviceability.enforce",
            "ride.dropOutsideArea",
            "ride.cancellation.driverArrivingFee",
            "pricing.zones.enabled",
            "pricing.outsideArea.perKmFee",
            "pricing.longPickup.freeKm",
            "pricing.longPickup.perKmFee",
            "pricing.longPickup.maxFee",
            "pricing.nightStart",
            "pricing.nightEnd");

    private CityAreaConstants() {
    }
}
