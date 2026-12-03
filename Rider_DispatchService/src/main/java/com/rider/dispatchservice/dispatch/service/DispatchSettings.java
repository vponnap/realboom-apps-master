package com.rider.dispatchservice.dispatch.service;

import com.railcab.configclient.ConfigClient;
import com.rider.dispatchservice.dispatch.model.DispatchMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * The dispatch settings the engine reads at run time. Each getter returns the live value from
 * Rider_ConfigService when live config is enabled ({@code rider.config.live.enabled=true}), and the
 * value of {@link DispatchProperties} (or the catalogue default in {@link DispatchConstants}) otherwise, which is also
 * the fallback when Config is unreachable. Keeping those as the fallback means behaviour is unchanged until live
 * config is switched on.
 * <p>
 * Live getters take the ride's city and organization: the city picks a city override, and the organization is passed
 * explicitly because Kafka-consumer and scheduler threads carry no request organization (MDC). A null city reads the
 * organization/global value; a null organization falls back to the current request's, else shared values only.
 * <p>
 * Exception: the offer time-to-live is read without a city. The offer sweep expires offers of every organization in
 * one query, and the accept check must agree with it, so a per-city value could expire an offer the driver was still
 * shown as open.
 */
@Component
public class DispatchSettings {

    private static final Logger log = LoggerFactory.getLogger(DispatchSettings.class);

    private final DispatchProperties properties;
    private final ConfigClient configClient;

    @Autowired
    public DispatchSettings(DispatchProperties properties, ObjectProvider<ConfigClient> configClient) {
        this(properties, configClient.getIfAvailable());
    }

    /** Settings backed by the properties alone, with no live config. */
    public DispatchSettings(DispatchProperties properties) {
        this(properties, (ConfigClient) null);
    }

    private DispatchSettings(DispatchProperties properties, ConfigClient configClient) {
        this.properties = properties;
        this.configClient = configClient;
    }

    /** Batch size actually used: 1 in SEQUENTIAL mode, otherwise the batch size (minimum 1). */
    public int effectiveBatchSize(String cityCode, String tenantId) {
        return mode(cityCode, tenantId) == DispatchMode.SEQUENTIAL ? 1 : Math.max(1, batchSize(cityCode, tenantId));
    }

    public int batchSize(String cityCode, String tenantId) {
        return integer(DispatchSettingKeys.BATCH_SIZE, cityCode, tenantId, properties.getBatchSize());
    }

    /** Offer time-to-live in seconds, without a city (see the class comment). */
    public int offerTtlSeconds() {
        return configClient == null ? properties.getOfferTtlSeconds()
                : configClient.getInt(DispatchSettingKeys.OFFER_TTL_SECONDS, properties.getOfferTtlSeconds());
    }

    public int maxRounds(String cityCode, String tenantId) {
        return integer(DispatchSettingKeys.MAX_ROUNDS, cityCode, tenantId, properties.getMaxRounds());
    }

    public int searchDeadlineSeconds(String cityCode, String tenantId) {
        return integer(DispatchSettingKeys.SEARCH_DEADLINE_SECONDS, cityCode, tenantId,
                properties.getSearchDeadlineSeconds());
    }

    public int emptyRoundRetrySeconds(String cityCode, String tenantId) {
        return integer(DispatchSettingKeys.EMPTY_ROUND_RETRY_SECONDS, cityCode, tenantId,
                properties.getEmptyRoundRetrySeconds());
    }

    public double acceptanceRateInfluenceKm(String cityCode, String tenantId) {
        return decimal(DispatchSettingKeys.ACCEPTANCE_RATE_INFLUENCE_KM, cityCode, tenantId,
                properties.getAcceptanceRateInfluenceKm());
    }

    /** Optional NMS event key for withdrawn offers; blank sends nothing. Not a live setting. */
    public String withdrawnNotificationEvent() {
        return properties.getWithdrawnNotificationEvent();
    }

    /** How far back the offer sweep looks, in minutes. Not a live setting. */
    public int offerSweepWindowMinutes() {
        return properties.getOfferSweepWindowMinutes();
    }

    /** Most candidates asked of the Location service per radius; 0 means no limit. Not a live setting. */
    public int candidateLimit() {
        return properties.getCandidateLimit();
    }

    public DispatchMode mode(String cityCode, String tenantId) {
        if (configClient == null) {
            return properties.getMode();
        }
        String configured = configClient.getString(DispatchSettingKeys.MODE, cityCode, tenantId,
                properties.getMode().name());
        try {
            return DispatchMode.valueOf(configured.trim().toUpperCase());
        } catch (IllegalArgumentException | NullPointerException e) {
            log.warn("Ignoring unknown value for setting {}; using {}", DispatchSettingKeys.MODE, properties.getMode());
            return properties.getMode();
        }
    }

    /**
     * The radius steps (km) a search tries, in order. Resolution: the radius the request pinned, else the entry for
     * the vehicle type in {@code dispatch.searchRadiiKmByVehicleType}, else {@code dispatch.searchRadiiKm}, else
     * {@link DispatchConstants#SEARCH_RADII_KM}. A missing or invalid value moves on to the next source with a warning
     * naming the key (never the value). Every step is capped at {@link #maxPickupDistanceKm}.
     *
     * @param vehicleType       the ride's vehicle type, null when unknown
     * @param requestedRadiusKm a radius the request pinned (used alone), null or not positive for none
     */
    public double[] searchRadiiKm(String vehicleType, Double requestedRadiusKm, String cityCode, String tenantId) {
        double capKm = maxPickupDistanceKm(cityCode, tenantId);
        if (requestedRadiusKm != null && requestedRadiusKm > 0 && Double.isFinite(requestedRadiusKm)) {
            return new double[]{Math.min(requestedRadiusKm, capKm)};
        }
        return SearchRadiusSteps.capped(configuredSteps(vehicleType, cityCode, tenantId), capKm);
    }

    /** Hard cap (km) on how far away an offered driver may be; the catalogue default when missing or not positive. */
    public double maxPickupDistanceKm(String cityCode, String tenantId) {
        double cap = decimal(DispatchSettingKeys.MAX_PICKUP_DISTANCE_KM, cityCode, tenantId,
                DispatchConstants.DEFAULT_MAX_PICKUP_DISTANCE_KM);
        if (cap > 0 && Double.isFinite(cap)) {
            return cap;
        }
        log.warn("Ignoring invalid value for setting {}; using {}", DispatchSettingKeys.MAX_PICKUP_DISTANCE_KM,
                DispatchConstants.DEFAULT_MAX_PICKUP_DISTANCE_KM);
        return DispatchConstants.DEFAULT_MAX_PICKUP_DISTANCE_KM;
    }

    /** When true, only drivers registered in the ride's city are offered the ride. */
    public boolean restrictToCityDrivers(String cityCode, String tenantId) {
        return configClient == null ? DispatchConstants.DEFAULT_RESTRICT_TO_CITY_DRIVERS
                : configClient.getBoolean(DispatchSettingKeys.RESTRICT_TO_CITY_DRIVERS, cityCode, tenantId,
                DispatchConstants.DEFAULT_RESTRICT_TO_CITY_DRIVERS);
    }

    /** Longest estimated drive to the pickup, in minutes, a candidate may have; 0 (or less) switches the check off. */
    public int maxPickupEtaMinutes(String cityCode, String tenantId) {
        return integer(DispatchSettingKeys.MAX_PICKUP_ETA_MINUTES, cityCode, tenantId,
                DispatchConstants.DEFAULT_MAX_PICKUP_ETA_MINUTES);
    }

    /** Average speed (km/h) used to estimate the drive to the pickup. */
    public double avgPickupSpeedKmph(String cityCode, String tenantId) {
        return decimal(DispatchSettingKeys.AVG_PICKUP_SPEED_KMPH, cityCode, tenantId,
                DispatchConstants.DEFAULT_AVG_PICKUP_SPEED_KMPH);
    }

    /** When true, a pickup inside a queue-enabled zone is offered first to the drivers waiting in that zone. */
    public boolean airportQueueEnabled(String cityCode, String tenantId) {
        return configClient == null ? DispatchConstants.DEFAULT_AIRPORT_QUEUE_ENABLED
                : configClient.getBoolean(DispatchSettingKeys.AIRPORT_QUEUE_ENABLED, cityCode, tenantId,
                DispatchConstants.DEFAULT_AIRPORT_QUEUE_ENABLED);
    }

    private double[] configuredSteps(String vehicleType, String cityCode, String tenantId) {
        if (configClient == null) {
            return DispatchConstants.SEARCH_RADII_KM;
        }
        SearchRadiusSteps.VehicleEntry byVehicle = SearchRadiusSteps.forVehicleType(
                configClient.getString(DispatchSettingKeys.SEARCH_RADII_KM_BY_VEHICLE_TYPE, cityCode, tenantId,
                        DispatchConstants.DEFAULT_SEARCH_RADII_KM_BY_VEHICLE_TYPE_JSON), vehicleType);
        if (!byVehicle.valid()) {
            log.warn("Ignoring invalid value for setting {}; using {}",
                    DispatchSettingKeys.SEARCH_RADII_KM_BY_VEHICLE_TYPE, DispatchSettingKeys.SEARCH_RADII_KM);
        } else if (byVehicle.steps() != null) {
            return byVehicle.steps();
        }
        Optional<double[]> steps = SearchRadiusSteps.parse(configClient.getString(DispatchSettingKeys.SEARCH_RADII_KM,
                cityCode, tenantId, DispatchConstants.DEFAULT_SEARCH_RADII_KM_JSON));
        if (steps.isEmpty()) {
            log.warn("Ignoring invalid value for setting {}; using the built-in radius steps",
                    DispatchSettingKeys.SEARCH_RADII_KM);
        }
        return steps.orElse(DispatchConstants.SEARCH_RADII_KM);
    }

    private int integer(String key, String cityCode, String tenantId, int fallback) {
        return configClient == null ? fallback : configClient.getInt(key, cityCode, tenantId, fallback);
    }

    private double decimal(String key, String cityCode, String tenantId, double fallback) {
        if (configClient == null) {
            return fallback;
        }
        BigDecimal value = configClient.getDecimal(key, cityCode, tenantId, BigDecimal.valueOf(fallback));
        return value == null ? fallback : value.doubleValue();
    }
}
