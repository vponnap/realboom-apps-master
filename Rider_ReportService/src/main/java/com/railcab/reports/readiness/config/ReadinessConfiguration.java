package com.railcab.reports.readiness.config;

import java.time.Clock;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.railcab.reports.readiness.application.ReadinessSettings;
import com.railcab.reports.readiness.application.ReportsReadinessService;
import com.railcab.reports.readiness.domain.ReportsReadinessPort;

/** Wiring of the application-readiness use case: limits from {@link ReadinessProperties}, the port's adapter. */
@Configuration
@EnableConfigurationProperties(ReadinessProperties.class)
public class ReadinessConfiguration {

    /** @return the readiness limits */
    @Bean
    ReadinessSettings readinessSettings(ReadinessProperties properties) {
        return new ReadinessSettings(properties.timeBudget(), properties.maxConcurrency(), properties.queueCapacity());
    }

    /** @return the readiness use case (its worker pool is shut down when the context closes) */
    @Bean
    ReportsReadinessService reportsReadinessService(ReportsReadinessPort port, Clock clock,
            ReadinessSettings settings) {
        return new ReportsReadinessService(port, clock, settings);
    }
}
