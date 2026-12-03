package com.rider.pricingservice.config;

import com.railcab.configclient.ConfigClient;
import com.railcab.configclient.ConfigClientOptions;
import com.railcab.configclient.city.CityLocator;
import com.railcab.configclient.vehicle.VehicleTypeCatalogue;
import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.TenantIdPropagation;
import com.railcab.resilient.ResilientCaller;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Clock;
import java.time.Duration;

/**
 * Live settings and city service areas from Rider_ConfigService. Off by default ({@code rider.config.live.enabled=false}):
 * only when it is switched on does pricing read its settings from Config instead of its own properties, and only then
 * can it tell which city a pickup point is in ({@link CityLocator}); without it a city comes only from the request.
 */
@Configuration
@ConditionalOnProperty(name = "rider.config.live.enabled", havingValue = "true")
public class ConfigClientConfig {

    /** Name of the Config downstream in the resilient caller (breaker, metrics). */
    private static final String CONFIG_DOWNSTREAM = "config-service";
    /** Path of the Config API under the service URL. */
    private static final String CONFIG_API_PATH = "/api/v1/config";
    /** Time limit of one call to Config. */
    private static final Duration CONFIG_CALL_TIMEOUT = Duration.ofSeconds(2);

    @Bean
    public ConfigClientOptions configClientOptions(
            @Value("${rider.internal.service-token}") String serviceToken,
            @Value("${rider.config.poll-interval-seconds:30}") long pollIntervalSeconds) {
        ConfigClientOptions defaults = ConfigClientOptions.of(serviceToken);
        return new ConfigClientOptions(serviceToken, Duration.ofSeconds(pollIntervalSeconds),
                defaults.maxCacheEntries(), defaults.staleTtl());
    }

    @Bean(initMethod = "start", destroyMethod = "close")
    public ConfigClient configClient(@Value("${rider.config.url:http://localhost:9102}") String configServiceUrl,
                                     ConfigClientOptions options) {
        return new ConfigClient(configWebClient(configServiceUrl), configCaller(), options, Clock.systemUTC());
    }

    /** Which operating city a point is in, from Config's service-area list (cached per organization, never throws). */
    @Bean
    public CityLocator cityLocator(@Value("${rider.config.url:http://localhost:9102}") String configServiceUrl,
                                   ConfigClientOptions options) {
        return new CityLocator(configWebClient(configServiceUrl), configCaller(), options, Clock.systemUTC());
    }

    /**
     * Which vehicle-type codes exist in the Config catalogue (cached per organization, never throws). Pricing asks it only
     * when an admin saves a rate card or a geo zone, and accepts every code while Config cannot answer.
     */
    @Bean
    public VehicleTypeCatalogue vehicleTypeCatalogue(@Value("${rider.config.url:http://localhost:9102}") String configServiceUrl,
                                                     ConfigClientOptions options) {
        return new VehicleTypeCatalogue(configWebClient(configServiceUrl), configCaller(), options, Clock.systemUTC());
    }

    private static WebClient configWebClient(String configServiceUrl) {
        return WebClient.builder()
                .filter(CorrelationIdPropagation.filter())
                .filter(TenantIdPropagation.filter())
                .baseUrl(configServiceUrl + CONFIG_API_PATH)
                .build();
    }

    private static ResilientCaller configCaller() {
        return new ResilientCaller(CONFIG_DOWNSTREAM, ResilienceProfile.defaults().withCallTimeout(CONFIG_CALL_TIMEOUT));
    }
}
