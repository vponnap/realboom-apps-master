package com.railcab.franchise.config;

import java.time.Clock;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

import com.railcab.configclient.ConfigClientOptions;
import com.railcab.configclient.city.CityLocator;
import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;

/**
 * The operating-city locator of Rider_ConfigService (service token), used to find the place at a map point for the demand prompt.
 * It reads the organization's city list only when asked and caches it, and it never throws: with Config down and nothing
 * cached, a point finds no place. Config does not call this service, so this makes no call cycle.
 */
@Configuration
public class CityLocatorConfig {

    @Bean
    public CityLocator cityLocator(@Value("${franchise.config.url}") String configServiceUrl,
                                   @Value("${rider.internal.service-token}") String serviceToken,
                                   @Value("${franchise.config.poll-interval-seconds:30}") long pollIntervalSeconds) {
        WebClient webClient = WebClient.builder().filter(CorrelationIdPropagation.filter()).baseUrl(configServiceUrl + "/api/v1/config").build();
        ResilientCaller caller = new ResilientCaller("config-cities", ResilienceProfile.defaults().withCallTimeout(Duration.ofSeconds(2)));
        ConfigClientOptions defaults = ConfigClientOptions.of(serviceToken);
        ConfigClientOptions options = new ConfigClientOptions(serviceToken, Duration.ofSeconds(pollIntervalSeconds), defaults.maxCacheEntries(), defaults.staleTtl());
        return new CityLocator(webClient, caller, options, Clock.systemUTC());
    }
}
