package com.railcab.train.config;

import com.railcab.configclient.ConfigClient;
import com.railcab.configclient.ConfigClientOptions;
import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.TenantIdPropagation;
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
 * when it is switched on does train read its tunables from Config instead of its own properties.
 */
@Configuration
@ConditionalOnProperty(name = "rider.config.live.enabled", havingValue = "true")
public class ConfigClientConfig {

    @Bean(initMethod = "start", destroyMethod = "close")
    public ConfigClient configClient(
            @Value("${rider.config.url:http://localhost:9102}") String configServiceUrl,
            @Value("${rider.internal.service-token:}") String serviceToken,
            @Value("${rider.config.poll-interval-seconds:30}") long pollIntervalSeconds) {
        WebClient webClient = WebClient.builder()
                .filter(CorrelationIdPropagation.filter()).filter(TenantIdPropagation.filter())
                .baseUrl(configServiceUrl + ConfigConstants.CONFIG_API_PATH)
                .build();
        ResilientCaller caller = new ResilientCaller(ConfigConstants.CONFIG_CALLER_NAME,
                ResilienceProfile.defaults().withCallTimeout(ConfigConstants.CONFIG_CALL_TIMEOUT));
        ConfigClientOptions defaults = ConfigClientOptions.of(serviceToken);
        ConfigClientOptions options = new ConfigClientOptions(serviceToken, Duration.ofSeconds(pollIntervalSeconds),
                defaults.maxCacheEntries(), defaults.staleTtl());
        return new ConfigClient(webClient, caller, options, Clock.systemUTC());
    }
}
