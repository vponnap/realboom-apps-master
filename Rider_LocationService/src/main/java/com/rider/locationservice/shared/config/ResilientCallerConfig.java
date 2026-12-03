package com.rider.locationservice.shared.config;

import com.rider.locationservice.shared.LocationCommonConstants;
import com.railcab.resilient.ResilientCaller;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** {@link ResilientCaller} for the Dispatch stale-offline call, built from {@code rider.downstream.dispatch.*}. */
@Configuration
@RequiredArgsConstructor
public class ResilientCallerConfig {

    private final DownstreamResilienceProperties properties;

    @Bean
    public ResilientCaller dispatchResilientCaller() {
        return new ResilientCaller(LocationCommonConstants.DISPATCH_SERVICE_NAME, properties.getDispatch().toProfile());
    }
}
