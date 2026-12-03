package com.railcab.train.admin.dashboard.rollup;

import java.time.Clock;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The clock the rollup reads "now" from; a test replaces it with a fixed one. */
@Configuration
public class RollupClockConfig {

    @Bean
    @ConditionalOnMissingBean(Clock.class)
    Clock rollupClock() {
        return Clock.systemUTC();
    }
}
