package com.rider.paymentservice.salesettlement.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * {@code rider.sale-settlement.*}: telling Rider_WalletService that a gateway sale's money arrived (or never will).
 *
 * @param enabled        false stores nothing and sends nothing (the wallet then holds gateway sales until someone settles them)
 * @param batchSize      most requests sent per run
 * @param initialBackoff wait before the second try; doubles after each failure (a sale is booked after its capture, so the first
 *                       settle often finds no sale yet)
 * @param maxBackoff     ceiling of the wait between two tries
 * @param maxAttempts    failed tries after which a request is given up (FAILED, logged at ERROR); the wallet's daily
 *                       STALE_SETTLEMENT alert still reports the sale
 */
@ConfigurationProperties(prefix = "rider.sale-settlement")
public record SaleSettlementProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("100") int batchSize,
        @DefaultValue("30s") Duration initialBackoff,
        @DefaultValue("1h") Duration maxBackoff,
        @DefaultValue("80") int maxAttempts) {

    public SaleSettlementProperties {
        if (batchSize < 1) {
            throw new IllegalArgumentException("rider.sale-settlement.batch-size must be at least 1");
        }
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("rider.sale-settlement.max-attempts must be at least 1");
        }
        if (initialBackoff.isNegative() || initialBackoff.isZero() || maxBackoff.compareTo(initialBackoff) < 0) {
            throw new IllegalArgumentException("rider.sale-settlement backoff must be positive and max-backoff >= initial-backoff");
        }
    }
}
