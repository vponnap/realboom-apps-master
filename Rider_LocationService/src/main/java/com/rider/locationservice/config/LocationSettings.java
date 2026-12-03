package com.rider.locationservice.config;

import com.railcab.configclient.ConfigClient;
import com.rider.locationservice.geo.GeoIndexProperties;
import com.rider.locationservice.geo.LocationFilterProperties;
import com.rider.locationservice.location.heartbeat.HeartbeatProperties;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Duration;

/**
 * The location settings read at run time. Each getter returns the live value from Rider_ConfigService when
 * live config is enabled ({@code rider.config.live.enabled=true}), and the value of the matching properties
 * class otherwise, which is also the fallback when Config is unreachable. Behaviour is therefore unchanged
 * until live config is switched on.
 */
@Component
public class LocationSettings {

    private final HeartbeatProperties heartbeat;
    private final GeoIndexProperties geoIndex;
    private final LocationFilterProperties filter;
    private final ConfigClient configClient;

    @Autowired
    public LocationSettings(HeartbeatProperties heartbeat, GeoIndexProperties geoIndex,
                            LocationFilterProperties filter, ObjectProvider<ConfigClient> configClient) {
        this(heartbeat, geoIndex, filter, configClient.getIfAvailable());
    }

    /** Settings backed by the properties alone, with no live config. */
    public LocationSettings(HeartbeatProperties heartbeat, GeoIndexProperties geoIndex,
                            LocationFilterProperties filter) {
        this(heartbeat, geoIndex, filter, (ConfigClient) null);
    }

    private LocationSettings(HeartbeatProperties heartbeat, GeoIndexProperties geoIndex,
                             LocationFilterProperties filter, ConfigClient configClient) {
        this.heartbeat = heartbeat;
        this.geoIndex = geoIndex;
        this.filter = filter;
        this.configClient = configClient;
    }

    /** Seconds without a ping after which a driver is considered silent. */
    public int heartbeatStaleAfterSeconds() {
        int fallback = heartbeat.getStaleAfterSeconds();
        if (configClient == null) {
            return fallback;
        }
        return (int) configClient.getDuration(LocationSettingKeys.HEARTBEAT_STALE_AFTER_SECONDS,
                Duration.ofSeconds(fallback)).toSeconds();
    }

    /** Default nearby-driver search radius in km. */
    public double surgeRadiusKm() {
        if (configClient == null) {
            return geoIndex.getSurgeRadiusKm();
        }
        return configClient.getDecimal(LocationSettingKeys.SURGE_RADIUS_KM,
                BigDecimal.valueOf(geoIndex.getSurgeRadiusKm())).doubleValue();
    }

    /** Implied speed (km/h) above which a location jump is treated as a GPS glitch. */
    public double maxPlausibleSpeedKmh() {
        if (configClient == null) {
            return filter.getMaxPlausibleSpeedKmh();
        }
        return configClient.getInt(LocationSettingKeys.MAX_PLAUSIBLE_SPEED_KMH,
                (int) Math.round(filter.getMaxPlausibleSpeedKmh()));
    }

    /**
     * Radius (km) of the customer's "cars near you" map for the city at the point ({@code geo.nearbyDisplayRadiusKm}).
     * A null city reads the organization/global value, a null organization the current request's. Without live
     * config this is the existing default search radius, so behaviour is unchanged until live config is on; a
     * non-positive live value falls back to the catalogue default.
     */
    public double nearbyDisplayRadiusKm(String cityCode, String tenantId) {
        if (configClient == null) {
            return surgeRadiusKm();
        }
        BigDecimal fallback = new BigDecimal(LocationSettingKeys.NEARBY_DISPLAY_RADIUS_KM_DEFAULT);
        BigDecimal value = configClient.getDecimal(LocationSettingKeys.NEARBY_DISPLAY_RADIUS_KM, cityCode, tenantId,
                fallback);
        return value != null && value.signum() > 0 ? value.doubleValue() : fallback.doubleValue();
    }
}
