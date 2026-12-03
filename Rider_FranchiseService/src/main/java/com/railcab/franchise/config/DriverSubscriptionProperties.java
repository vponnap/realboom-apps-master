package com.railcab.franchise.config;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import com.railcab.franchise.domain.subscription.DriverSubscriptionSettings;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Driver subscriptions ({@code franchise.driver-subscription.*}, docs/DRIVER_FRANCHISE_SUBSCRIPTION_PLAN.md D5-D11). The job runs
 * every {@code interval-ms} (property read by the job's schedule).
 *
 * @param duesLimit          most dues a driver may have after a charge (₹300); a charge above it is not taken
 * @param duesLimitByTenant  an organization's own limit, by organization id ({@code dues-limit-by-tenant.<tenantId>=500})
 * @param renewalGrace       how long past its period an auto-renewing subscription still counts as active while the renewal runs
 * @param blockedRetry       how long a subscription blocked by dues waits before it is tried again
 * @param batchSize          most rows one job step claims
 * @param leaseSeconds       how long an instance holds a claimed row
 */
@Validated
@ConfigurationProperties(prefix = "franchise.driver-subscription")
public record DriverSubscriptionProperties(@DefaultValue("300") @NotNull @DecimalMin("0") BigDecimal duesLimit,
                                           Map<String, BigDecimal> duesLimitByTenant,
                                           @DefaultValue("PT2H") @NotNull Duration renewalGrace,
                                           @DefaultValue("PT30M") @NotNull Duration blockedRetry,
                                           @DefaultValue("100") @Min(1) int batchSize,
                                           @DefaultValue("120") @Min(5) int leaseSeconds) {

    /** @return the settings the domain reads, with whether the sales journal is on */
    public DriverSubscriptionSettings toSettings(boolean salesJournalEnabled) {
        return new DriverSubscriptionSettings(duesLimit, duesLimitByTenant, renewalGrace, blockedRetry, batchSize,
                Duration.ofSeconds(leaseSeconds), salesJournalEnabled);
    }
}
