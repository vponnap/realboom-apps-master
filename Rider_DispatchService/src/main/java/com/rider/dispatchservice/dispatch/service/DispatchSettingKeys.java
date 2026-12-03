package com.rider.dispatchservice.dispatch.service;

/**
 * Keys of the dispatch settings in Rider_ConfigService's catalogue
 * ({@code config-definitions.json}). The names are queryable history there; never rename them.
 */
public final class DispatchSettingKeys {

    public static final String MODE = "dispatch.mode";
    public static final String BATCH_SIZE = "dispatch.batchSize";
    public static final String OFFER_TTL_SECONDS = "dispatch.offerTtlSeconds";
    public static final String MAX_ROUNDS = "dispatch.maxRounds";
    public static final String SEARCH_DEADLINE_SECONDS = "dispatch.searchDeadlineSeconds";
    public static final String EMPTY_ROUND_RETRY_SECONDS = "dispatch.emptyRoundRetrySeconds";
    public static final String ACCEPTANCE_RATE_INFLUENCE_KM = "dispatch.acceptanceRateInfluenceKm";
    public static final String NO_DRIVER_TIMEOUT_MINUTES = "dispatch.noDriverTimeoutMinutes";

    /** City service areas and radius (docs/CITY_SERVICE_AREA_RADIUS_AND_FARES.md 7.3 / 7.5). */
    public static final String SEARCH_RADII_KM = "dispatch.searchRadiiKm";
    public static final String SEARCH_RADII_KM_BY_VEHICLE_TYPE = "dispatch.searchRadiiKmByVehicleType";
    public static final String MAX_PICKUP_DISTANCE_KM = "dispatch.maxPickupDistanceKm";
    public static final String RESTRICT_TO_CITY_DRIVERS = "dispatch.restrictToCityDrivers";
    public static final String MAX_PICKUP_ETA_MINUTES = "dispatch.maxPickupEtaMinutes";
    public static final String AVG_PICKUP_SPEED_KMPH = "dispatch.avgPickupSpeedKmph";
    public static final String AIRPORT_QUEUE_ENABLED = "dispatch.airportQueue.enabled";

    private DispatchSettingKeys() {
    }
}
