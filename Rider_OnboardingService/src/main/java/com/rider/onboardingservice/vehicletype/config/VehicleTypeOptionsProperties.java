package com.rider.onboardingservice.vehicletype.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Where the onboarding forms' vehicle types come from ({@code onboarding.vehicle-types.*}).
 *
 * @param enabled      read them from Rider_ConfigService (default); false serves the options stored in the form
 * @param configUrl    explicit Config base URL (e.g. {@code http://config:9102}); blank uses {@code discoveryUrl} through Eureka
 * @param discoveryUrl Config API root by its Eureka id
 * @param cacheTtl     how long a list is used before Config is asked again (default 60 s); the last list is kept for outages
 * @param callTimeout  how long one call to Config may take (default 3 s)
 */
@ConfigurationProperties(prefix = "onboarding.vehicle-types")
public record VehicleTypeOptionsProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("") String configUrl,
        @DefaultValue("http://REALBOOM-CONFIGSERVICE/api/v1/config") String discoveryUrl,
        @DefaultValue("60s") Duration cacheTtl,
        @DefaultValue("3s") Duration callTimeout) {

    /** Used when a duration is missing or not positive. */
    public static final Duration DEFAULT_CACHE_TTL = Duration.ofSeconds(60);
    public static final Duration DEFAULT_CALL_TIMEOUT = Duration.ofSeconds(3);
    /** Path of the Config API under an explicit {@link #configUrl}. */
    public static final String CONFIG_API_ROOT = "/api/v1/config";

    public VehicleTypeOptionsProperties {
        if (cacheTtl == null || cacheTtl.isZero() || cacheTtl.isNegative()) {
            cacheTtl = DEFAULT_CACHE_TTL;
        }
        if (callTimeout == null || callTimeout.isZero() || callTimeout.isNegative()) {
            callTimeout = DEFAULT_CALL_TIMEOUT;
        }
    }

    /** The Config API root to call: the explicit URL plus the API path, else the discovery URL. */
    public String apiRoot() {
        return configUrl != null && !configUrl.isBlank() ? configUrl.trim() + CONFIG_API_ROOT : discoveryUrl;
    }

    /** True when the call goes through Eureka (no explicit URL). */
    public boolean viaDiscovery() {
        return configUrl == null || configUrl.isBlank();
    }
}
