package com.railcab.wallet.application;

import com.railcab.wallet.domain.model.Money;

import java.time.Duration;

/**
 * Business limits and switches the use cases need, built from {@code railcab.wallet.*} by the configuration layer
 * (the application never reads properties itself).
 *
 * @param maxPerLoad           largest single agent load
 * @param maxDailyLoadPerAgent most an agent may load per UTC day
 * @param maxPerConsume        largest single consume or hold
 * @param defaultHoldTtl       hold lifetime when the caller gives none
 * @param maxHoldTtl           longest hold lifetime a caller may ask for
 * @param purchaseEnabled      whether {@code /internal/purchases} is open (v1: false)
 * @param defaultTenant        tenant used when a token has no tenantId (and for internal callers)
 * @param lookupMaxResults     most users returned by the customer lookup
 * @param outboxBatchSize      events relayed per round
 * @param outboxMaxAttempts    delivery attempts before an event is marked FAILED
 * @param holdExpiryBatchSize  holds released per expiry round
 * @param schedulerLease       lease length of the scheduled jobs
 */
public record WalletSettings(Money maxPerLoad, Money maxDailyLoadPerAgent, Money maxPerConsume, Duration defaultHoldTtl,
                             Duration maxHoldTtl, boolean purchaseEnabled,
                             String defaultTenant, int lookupMaxResults, int outboxBatchSize, int outboxMaxAttempts,
                             int holdExpiryBatchSize, Duration schedulerLease) {
}
