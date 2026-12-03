package com.railcab.franchise.config;

import java.time.Clock;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

import com.railcab.configclient.ConfigClient;
import com.railcab.configclient.ConfigClientOptions;
import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;

/**
 * Live per-organization settings from Rider_ConfigService. Off by default ({@code franchise.config.live.enabled=false}, env
 * {@code FRANCHISE_CONFIG_LIVE_ENABLED}): until it is on, the service uses its own properties. Only background work reads
 * Config (the demand alert), never a request path, so Config may call this service without making a call cycle.
 */
@Configuration
@ConditionalOnProperty(name = "franchise.config.live.enabled", havingValue = "true")
public class ConfigClientConfig {

    @Bean(initMethod = "start", destroyMethod = "close")
    public ConfigClient configClient(@Value("${franchise.config.url}") String configServiceUrl,
                                     @Value("${rider.internal.service-token}") String serviceToken,
                                     @Value("${franchise.config.poll-interval-seconds:30}") long pollIntervalSeconds) {
        WebClient webClient = WebClient.builder().filter(CorrelationIdPropagation.filter()).baseUrl(configServiceUrl + "/api/v1/config").build();
        ResilientCaller caller = new ResilientCaller("config-service", ResilienceProfile.defaults().withCallTimeout(Duration.ofSeconds(2)));
        ConfigClientOptions defaults = ConfigClientOptions.of(serviceToken);
        ConfigClientOptions options = new ConfigClientOptions(serviceToken, Duration.ofSeconds(pollIntervalSeconds), defaults.maxCacheEntries(), defaults.staleTtl());
        return new ConfigClient(webClient, caller, options, Clock.systemUTC());
    }
}
