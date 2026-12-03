package com.railcab.wallet.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/** The clock every component uses, so tests can control time. */
@Configuration
public class ClockConfig {

    /** @return the UTC system clock */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
