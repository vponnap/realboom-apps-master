package com.railcab.wallet.config;

import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * Settings of the application-readiness endpoint ({@code railcab.wallet.readiness.*}), validated at startup.
 *
 * @param timeBudget     overall time one evaluation may take (default 2 s); also the SQL statement timeout
 * @param maxConcurrency most fact queries running at once across all requests (default 8)
 * @param queueCapacity  most fact queries waiting for a worker (default 32); beyond that a fact is UNKNOWN
 */
@Validated
@ConfigurationProperties(prefix = "railcab.wallet.readiness")
public record ReadinessProperties(Duration timeBudget, @Positive Integer maxConcurrency, @Positive Integer queueCapacity) {

    /** Applies defaults and refuses a non-positive budget. */
    public ReadinessProperties {
        timeBudget = timeBudget == null ? Duration.ofSeconds(2) : timeBudget;
        if (timeBudget.isNegative() || timeBudget.isZero()) {
            throw new IllegalArgumentException("railcab.wallet.readiness.time-budget must be positive");
        }
        maxConcurrency = maxConcurrency == null ? 8 : maxConcurrency;
        queueCapacity = queueCapacity == null ? 32 : queueCapacity;
    }
}
