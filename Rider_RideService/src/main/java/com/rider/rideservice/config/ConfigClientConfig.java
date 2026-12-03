package com.rider.rideservice.config;

import com.railcab.configclient.ConfigClient;
import com.railcab.configclient.ConfigClientOptions;
import com.railcab.configclient.city.CityLocator;
import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Clock;
import java.time.Duration;

/**
 * Live settings from Rider_ConfigService. Off by default ({@code rider.config.live.enabled=false}): only
 * when it is switched on does the ride service read its tunables from Config instead of its own properties,
 * and only then does it resolve the city of a pickup point ({@link CityLocator}). Both clients talk to the same
 * Config API with the same token, refresh interval and resilience profile.
 */
@Configuration
@ConditionalOnProperty(name = "rider.config.live.enabled", havingValue = "true")
public class ConfigClientConfig {

    private final String configServiceUrl;
    private final String serviceToken;
    private final long pollIntervalSeconds;

    public ConfigClientConfig(@Value("${rider.config.url:http://localhost:9102}") String configServiceUrl,
                              @Value("${rider.internal.service-token}") String serviceToken,
                              @Value("${rider.config.poll-interval-seconds:30}") long pollIntervalSeconds) {
        this.configServiceUrl = configServiceUrl;
        this.serviceToken = serviceToken;
        this.pollIntervalSeconds = pollIntervalSeconds;
    }

    @Bean(initMethod = "start", destroyMethod = "close")
    public ConfigClient configClient() {
        return new ConfigClient(webClient(), caller(ConfigConstants.CONFIG_CALLER_NAME), options(), Clock.systemUTC());
    }

    /** Which operating city a point is in, from Config's service-area list (cached per organization). */
    @Bean
    public CityLocator cityLocator() {
        return new CityLocator(webClient(), caller(ConfigConstants.CITY_CALLER_NAME), options(), Clock.systemUTC());
    }

    private WebClient webClient() {
        return WebClient.builder()
                .filter(CorrelationIdPropagation.filter())
                .baseUrl(configServiceUrl + ConfigConstants.CONFIG_API_PATH)
                .build();
    }

    private static ResilientCaller caller(String name) {
        return new ResilientCaller(name,
                ResilienceProfile.defaults().withCallTimeout(ConfigConstants.CONFIG_CALL_TIMEOUT));
    }

    private ConfigClientOptions options() {
        ConfigClientOptions defaults = ConfigClientOptions.of(serviceToken);
        return new ConfigClientOptions(serviceToken, Duration.ofSeconds(pollIntervalSeconds),
                defaults.maxCacheEntries(), defaults.staleTtl());
    }
}
