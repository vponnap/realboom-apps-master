package com.rider.dispatchservice.config;

import com.railcab.resilient.ResilientCaller;
import com.rider.dispatchservice.client.ClientConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** One {@link ResilientCaller} per downstream (Ride, Location, DMS, Pricing), built from {@code rider.downstream.*}. */
@Configuration
@RequiredArgsConstructor
public class ResilientCallerConfig {

    private final DownstreamResilienceProperties properties;

    @Bean
    public ResilientCaller rideResilientCaller() {
        return new ResilientCaller("ride-service", properties.getRide().toProfile());
    }

    @Bean
    public ResilientCaller locationResilientCaller() {
        return new ResilientCaller("location-service", properties.getLocation().toProfile());
    }

    @Bean
    public ResilientCaller pricingResilientCaller() {
        return new ResilientCaller(ClientConstants.PRICING_DOWNSTREAM, properties.getPricing().toProfile());
    }

    @Bean
    public ResilientCaller franchiseResilientCaller() {
        return new ResilientCaller(ClientConstants.FRANCHISE_DOWNSTREAM, properties.getFranchise().toProfile());
    }

    @Bean
    public ResilientCaller dmsResilientCaller() {
        return new ResilientCaller("dms-service", properties.getDms().toProfile());
    }
}
