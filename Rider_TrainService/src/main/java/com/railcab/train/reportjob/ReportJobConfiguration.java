package com.railcab.train.reportjob;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/** Wiring of the report job feature. */
@Configuration
public class ReportJobConfiguration {

    /**
     * The UTC clock all job timestamps come from (tests replace it); skipped when the application defines one.
     *
     * @return the system UTC clock
     */
    @Bean
    @ConditionalOnMissingBean(Clock.class)
    public Clock reportJobClock() {
        return Clock.systemUTC();
    }
}
