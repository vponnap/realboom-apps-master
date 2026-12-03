package com.railcab.franchise.config;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * The sale posting outbox relay ({@code franchise.sale-outbox.*}, docs/FRANCHISE_PLAN.md step 11): paid sales stored while
 * Rider_WalletService was unreachable are booked by a job every {@code interval-ms} (property read by the job's schedule).
 *
 * @param batchSize        most sales one relay run sends
 * @param leaseSeconds     how long one instance holds a claimed sale before another may take it
 * @param maxBackoffMinutes the longest wait between two attempts of one sale (the wait doubles from 30 seconds up to it)
 */
@Validated
@ConfigurationProperties(prefix = "franchise.sale-outbox")
public record SaleOutboxProperties(@DefaultValue("50") @Min(1) int batchSize,
                                   @DefaultValue("60") @Min(5) int leaseSeconds,
                                   @DefaultValue("30") @Min(1) int maxBackoffMinutes) {
}
