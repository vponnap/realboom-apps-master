package com.rider.customerservice.config;

import com.railcab.resilient.ResilientCaller;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** One {@link ResilientCaller} per downstream (Ride, UAM, DMS, Wallet, Audit, Franchise), built from {@code rider.downstream.*}. */
@Configuration
@RequiredArgsConstructor
public class ResilientCallerConfig {

    private final DownstreamResilienceProperties properties;

    @Bean
    public ResilientCaller rideResilientCaller() {
        return new ResilientCaller("ride-service", properties.getRide().toProfile());
    }

    @Bean
    public ResilientCaller uamResilientCaller() {
        return new ResilientCaller("uam-service", properties.getUam().toProfile());
    }

    @Bean
    public ResilientCaller dmsResilientCaller() {
        return new ResilientCaller("dms-service", properties.getDms().toProfile());
    }

    @Bean
    public ResilientCaller walletResilientCaller() {
        return new ResilientCaller("wallet-service", properties.getWallet().toProfile());
    }

    @Bean
    public ResilientCaller franchiseResilientCaller() {
        return new ResilientCaller("franchise-service", properties.getFranchise().toProfile());
    }
}
