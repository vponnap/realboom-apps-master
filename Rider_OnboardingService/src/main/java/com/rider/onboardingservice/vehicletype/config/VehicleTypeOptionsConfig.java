package com.rider.onboardingservice.vehicletype.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import com.rider.onboardingservice.integration.IntegrationConstants;
import com.rider.onboardingservice.vehicletype.adapter.out.ConfigVehicleTypeCatalog;
import com.rider.onboardingservice.vehicletype.adapter.out.ConfigVehicleTypeConstants;
import com.rider.onboardingservice.vehicletype.application.VehicleTypeOptionsService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Clock;

/** Wiring of the vehicle-type options: the Config catalogue adapter (when enabled) and the options service. No logic. */
@Configuration
@EnableConfigurationProperties(VehicleTypeOptionsProperties.class)
public class VehicleTypeOptionsConfig {

    @Bean
    public VehicleTypeOptionsService vehicleTypeOptionsService(VehicleTypeOptionsProperties properties,
                                                               @LoadBalanced WebClient.Builder loadBalanced,
                                                               @Value("${rider.internal.service-token:}") String serviceToken,
                                                               ObjectMapper objectMapper, Clock clock) {
        if (!properties.enabled()) {
            return new VehicleTypeOptionsService(null, clock, properties.cacheTtl());
        }
        WebClient webClient = (properties.viaDiscovery() ? loadBalanced.clone() : WebClient.builder())
                .filter(CorrelationIdPropagation.filter())
                .baseUrl(properties.apiRoot())
                .build();
        ResilientCaller caller = new ResilientCaller(ConfigVehicleTypeConstants.CALLER_NAME, ResilienceProfile.defaults()
                .withCallTimeout(properties.callTimeout()).withMaxAttempts(IntegrationConstants.RETRYING_MAX_ATTEMPTS));
        return new VehicleTypeOptionsService(new ConfigVehicleTypeCatalog(webClient, caller, serviceToken, objectMapper),
                clock, properties.cacheTtl());
    }
}
