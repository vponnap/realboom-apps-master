package com.matrimonial.api.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Turns on scheduling for the daily analytics rollup job (PostgreSQL only; off when the rollup is switched off). */
@Configuration
@EnableScheduling
@Profile("postgresql")
@ConditionalOnProperty(name = "matrimony.analytics.rollup.enabled", havingValue = "true", matchIfMissing = true)
public class AnalyticsRollupSchedulingConfig {
}
