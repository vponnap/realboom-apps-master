package com.railcab.franchise.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.railcab.franchise.domain.demand.DemandAlertLimits;

/** Wiring of the demand alert: the run limits from {@code franchise.demand-alert.*}. */
@Configuration
public class DemandAlertConfig {

    @Bean
    public DemandAlertLimits demandAlertLimits(DemandAlertProperties properties) {
        return new DemandAlertLimits(properties.maxOrganizations(), properties.maxPlaces());
    }
}
