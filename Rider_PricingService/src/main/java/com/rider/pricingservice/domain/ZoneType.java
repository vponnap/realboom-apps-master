package com.rider.pricingservice.domain;

import java.util.Locale;

/**
 * Kind of a geo zone (design CITY_SERVICE_AREA_RADIUS_AND_FARES.md, 7.6). Stored as text in {@code geo_zones.zone_type};
 * {@link #RESTRICTED} refuses pickups inside the zone just like {@code pickup_allowed = false}.
 */
public enum ZoneType {
    AIRPORT,
    RAILWAY_STATION,
    BUS_STAND,
    MALL,
    HIGH_DEMAND,
    RESTRICTED,
    OTHER;

    /**
     * The type named by {@code value} (case-insensitive), {@link #OTHER} for null or blank.
     *
     * @throws IllegalArgumentException when the name is not a known type
     */
    public static ZoneType fromValue(String value) {
        if (value == null || value.isBlank()) {
            return OTHER;
        }
        return valueOf(value.trim().toUpperCase(Locale.ROOT));
    }
}
