package com.rider.driverearningsservice.config;

import com.railcab.resilient.ResilientCaller;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** One {@link ResilientCaller} per downstream (Customer, Ride, Dispatch, Wallet), built from {@code rider.downstream.*}. */
@Configuration
@RequiredArgsConstructor
public class ResilientCallerConfig {

    private final DownstreamResilienceProperties properties;

    @Bean
    public ResilientCaller customerResilientCaller() {
        return new ResilientCaller("customer-service", properties.getCustomer().toProfile());
    }

    @Bean
    public ResilientCaller rideResilientCaller() {
        return new ResilientCaller("ride-service", properties.getRide().toProfile());
    }

    @Bean
    public ResilientCaller dispatchResilientCaller() {
        return new ResilientCaller("dispatch-service", properties.getDispatch().toProfile());
    }

    @Bean
    public ResilientCaller walletResilientCaller() {
        return new ResilientCaller("wallet-service", properties.getWallet().toProfile());
    }
}
