package com.railcab.wallet.config;

import com.railcab.configclient.ConfigClient;
import com.railcab.configclient.ConfigClientOptions;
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
 * Live settings from Rider_ConfigService. Off by default ({@code railcab.wallet.config.live.enabled=false}): only when it is
 * switched on does the wallet read its tunables from Config instead of its own properties. Changing a HIGH-risk setting in
 * Config goes through the Config service's own second-person approval.
 */
@Configuration
@ConditionalOnProperty(name = "railcab.wallet.config.live.enabled", havingValue = "true")
public class ConfigClientConfig {

    @Bean(initMethod = "start", destroyMethod = "close")
    public ConfigClient configClient(@Value("${railcab.wallet.config.url:http://localhost:9102}") String configServiceUrl,
                                     @Value("${rider.internal.service-token}") String serviceToken,
                                     @Value("${railcab.wallet.config.poll-interval-seconds:30}") long pollIntervalSeconds) {
        WebClient webClient = WebClient.builder().filter(CorrelationIdPropagation.filter()).baseUrl(configServiceUrl + "/api/v1/config").build();
        ResilientCaller caller = new ResilientCaller("config-service", ResilienceProfile.defaults().withCallTimeout(Duration.ofSeconds(2)));
        ConfigClientOptions defaults = ConfigClientOptions.of(serviceToken);
        ConfigClientOptions options = new ConfigClientOptions(serviceToken, Duration.ofSeconds(pollIntervalSeconds), defaults.maxCacheEntries(), defaults.staleTtl());
        return new ConfigClient(webClient, caller, options, Clock.systemUTC());
    }
}
