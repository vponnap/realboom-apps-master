package com.rider.dispatchservice.config;

import com.railcab.configclient.ConfigClient;
import com.railcab.configclient.ConfigClientOptions;
import com.railcab.configclient.city.CityLocator;
import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import com.rider.dispatchservice.client.ClientConstants;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Clock;
import java.time.Duration;

/**
 * Live settings from Rider_ConfigService. Off by default ({@code rider.config.live.enabled=false}): only
 * when it is switched on does dispatch read its tunables from Config instead of its own properties, and find a ride's
 * city from its pickup point.
 */
@Configuration
@ConditionalOnProperty(name = "rider.config.live.enabled", havingValue = "true")
public class ConfigClientConfig {

    /** Wiring-only names and timeout of the two Config callers. */
    private static final String CONFIG_DOWNSTREAM = "config-service";
    private static final String CITY_DOWNSTREAM = "config-city-service";
    private static final Duration CONFIG_CALL_TIMEOUT = Duration.ofSeconds(2);

    @Bean(initMethod = "start", destroyMethod = "close")
    public ConfigClient configClient(
            @Value("${rider.config.url:http://localhost:9102}") String configServiceUrl,
            @Value("${rider.internal.service-token}") String serviceToken,
            @Value("${rider.config.poll-interval-seconds:30}") long pollIntervalSeconds) {
        return new ConfigClient(configWebClient(configServiceUrl), configCaller(CONFIG_DOWNSTREAM),
                options(serviceToken, pollIntervalSeconds), Clock.systemUTC());
    }

    /**
     * Which operating city a point is in (Config's city service areas), used to find the city of a ride whose
     * ride-created event carries none. Same base URL, token and refresh interval as {@link #configClient}; its own
     * circuit breaker, so a slow city list cannot trip the settings reads.
     */
    @Bean
    public CityLocator cityLocator(
            @Value("${rider.config.url:http://localhost:9102}") String configServiceUrl,
            @Value("${rider.internal.service-token}") String serviceToken,
            @Value("${rider.config.poll-interval-seconds:30}") long pollIntervalSeconds) {
        return new CityLocator(configWebClient(configServiceUrl), configCaller(CITY_DOWNSTREAM),
                options(serviceToken, pollIntervalSeconds), Clock.systemUTC());
    }

    private static WebClient configWebClient(String configServiceUrl) {
        return WebClient.builder()
                .filter(CorrelationIdPropagation.filter())
                .baseUrl(configServiceUrl + ClientConstants.CONFIG_API_BASE)
                .build();
    }

    private static ResilientCaller configCaller(String name) {
        return new ResilientCaller(name, ResilienceProfile.defaults().withCallTimeout(CONFIG_CALL_TIMEOUT));
    }

    private static ConfigClientOptions options(String serviceToken, long pollIntervalSeconds) {
        ConfigClientOptions defaults = ConfigClientOptions.of(serviceToken);
        return new ConfigClientOptions(serviceToken, Duration.ofSeconds(pollIntervalSeconds),
                defaults.maxCacheEntries(), defaults.staleTtl());
    }
}
