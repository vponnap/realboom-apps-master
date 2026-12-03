package com.rider.rideservice.config;

import com.rider.rideservice.time.RideTimeProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Supplies the {@link Clock} used for ride timestamps. It is pinned to the legacy business zone
 * ({@code railcab.time.legacy-zone}, default Asia/Kolkata) because {@code scheduledAt} and
 * {@code createdAt} are stored as zone-less TIMESTAMPs written in that zone, and zone-less client
 * input is read in it. Tests swap in a fixed clock.
 */
@Configuration
@EnableConfigurationProperties(RideTimeProperties.class)
public class ClockConfig {

    @Bean
    public Clock clock(RideTimeProperties timeProperties) {
        return Clock.system(timeProperties.zone());
    }
}
