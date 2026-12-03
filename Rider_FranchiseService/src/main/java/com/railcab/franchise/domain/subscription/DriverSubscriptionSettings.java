package com.railcab.franchise.domain.subscription;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;

/**
 * Settings of driver subscriptions (from {@code franchise.driver-subscription.*}).
 *
 * @param defaultDuesLimit  most dues a driver may have after a charge, where the organization sets no limit of its own (₹300)
 * @param duesLimitByTenant an organization's own limit, by organization id
 * @param renewalGrace      how long past the end of a paid period an auto-renewing driver still counts as active
 * @param blockedRetry      how long a subscription blocked by dues waits before the renewal job tries again
 * @param batchSize         most rows one job run claims
 * @param lease             how long a claim lasts before another instance may take the row
 * @param salesJournalEnabled whether sales are booked in Wallet ({@code franchise.sales-journal.enabled}); off, nothing is charged
 */
public record DriverSubscriptionSettings(BigDecimal defaultDuesLimit, Map<String, BigDecimal> duesLimitByTenant, Duration renewalGrace,
                                         Duration blockedRetry, int batchSize, Duration lease, boolean salesJournalEnabled) {

    public DriverSubscriptionSettings {
        duesLimitByTenant = duesLimitByTenant == null ? Map.of() : Map.copyOf(duesLimitByTenant);
    }

    /** @return the dues limit of the organization */
    public BigDecimal duesLimit(String tenantId) {
        return duesLimitByTenant.getOrDefault(tenantId, defaultDuesLimit);
    }
}
