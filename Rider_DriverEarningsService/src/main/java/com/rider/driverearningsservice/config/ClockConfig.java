package com.rider.driverearningsservice.config;

import java.time.Clock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The clock business logic reads the time from, so tests can fix it. */
@Configuration
public class ClockConfig {

    @Bean
    @ConditionalOnMissingBean
    public Clock clock() {
        // the payout times are zone-less wall-clock, as requestedAt has always been stored (LocalDateTime.now())
        return Clock.systemDefaultZone();
    }
}
