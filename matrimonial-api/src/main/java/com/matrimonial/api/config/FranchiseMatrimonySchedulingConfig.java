package com.matrimonial.api.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Turns on scheduling for the franchise commission retry; off when the retry is switched off. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "app.franchise-matrimony.retry-enabled", havingValue = "true", matchIfMissing = true)
public class FranchiseMatrimonySchedulingConfig {
}
