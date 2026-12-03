package com.railcab.franchise.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * The nightly Franchise-Wallet sale reconciliation ({@code franchise.sale-reconciliation.*}, env {@code FRANCHISE_SALERECONCILIATION_*}).
 * The job's time is {@code franchise.sale-reconciliation.cron} (default {@code 0 0 3 * * *}, UTC). It runs only while the wallet is on
 * ({@code franchise.wallet.enabled}).
 *
 * @param enabled              run the nightly job at all
 * @param lookBackDays         how many UTC days before today each night checks again (1 = yesterday only)
 * @param retryFailedDays      how far back a day whose check failed is retried on later nights
 * @param maxEventsPerDay      most sales one side may hold for a day before the run is marked truncated
 * @param maxStoredMismatches  most mismatches stored per run (the count is always complete)
 * @param maxOrganizations     most organizations one night looks at
 * @param walletPageSize       SALE journals read from Wallet per call (Wallet allows at most 500)
 * @param leaseMinutes         how long a claimed day stays reserved for the instance checking it
 * @param recheckAfterHours    a day already checked less than this long ago is not checked again
 */
@Validated
@ConfigurationProperties(prefix = "franchise.sale-reconciliation")
public record SaleReconciliationProperties(@DefaultValue("true") boolean enabled,
                                           @DefaultValue("3") @Min(1) @Max(31) int lookBackDays,
                                           @DefaultValue("7") @Min(1) @Max(90) int retryFailedDays,
                                           @DefaultValue("20000") @Min(1) int maxEventsPerDay,
                                           @DefaultValue("1000") @Min(1) int maxStoredMismatches,
                                           @DefaultValue("500") @Min(1) int maxOrganizations,
                                           @DefaultValue("500") @Min(1) @Max(500) int walletPageSize,
                                           @DefaultValue("30") @Min(1) int leaseMinutes,
                                           @DefaultValue("12") @Min(1) int recheckAfterHours) {
}
