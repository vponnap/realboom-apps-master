package com.matrimonial.api.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Turns on scheduling for the background posting of matrimony sales; only while {@code app.sales-journal.enabled} is on. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "app.sales-journal.enabled", havingValue = "true")
public class MatrimonySalesJournalSchedulingConfig {
}
