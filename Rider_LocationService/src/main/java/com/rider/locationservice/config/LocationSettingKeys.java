package com.rider.locationservice.config;

/**
 * Keys of the location settings in Rider_ConfigService's catalogue
 * ({@code config-definitions.json}). The names are queryable history there; never rename them.
 */
public final class LocationSettingKeys {

    public static final String HEARTBEAT_STALE_AFTER_SECONDS = "location.heartbeatStaleAfterSeconds";
    public static final String SURGE_RADIUS_KM = "geo.surgeRadiusKm";
    public static final String MAX_PLAUSIBLE_SPEED_KMH = "location.maxPlausibleSpeedKmh";
    /** Radius (km) of "cars near you" on the customer home map; city-overridable. */
    public static final String NEARBY_DISPLAY_RADIUS_KM = "geo.nearbyDisplayRadiusKm";
    /** Catalogue default of {@link #NEARBY_DISPLAY_RADIUS_KM}. */
    public static final String NEARBY_DISPLAY_RADIUS_KM_DEFAULT = "3";

    private LocationSettingKeys() {
    }
}
