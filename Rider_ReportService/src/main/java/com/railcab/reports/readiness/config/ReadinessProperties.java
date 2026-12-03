package com.railcab.reports.readiness.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Settings of the application-readiness endpoint ({@code railcab.reports.readiness.*}), validated at startup.
 *
 * @param timeBudget     overall time one evaluation may take (default 2 s)
 * @param maxConcurrency most fact queries running at once across all requests (default 8)
 * @param queueCapacity  most fact queries waiting for a worker (default 32); beyond that a fact is UNKNOWN
 */
@Validated
@ConfigurationProperties(prefix = "railcab.reports.readiness")
public record ReadinessProperties(
        @NotNull @DefaultValue("2s") Duration timeBudget,
        @Positive @DefaultValue("8") int maxConcurrency,
        @Positive @DefaultValue("32") int queueCapacity) {

    /** Refuses a zero or negative budget. */
    public ReadinessProperties {
        if (timeBudget != null && (timeBudget.isNegative() || timeBudget.isZero())) {
            throw new IllegalArgumentException("railcab.reports.readiness.time-budget must be positive");
        }
    }
}
