package com.railcab.franchise.domain.subscription;

/**
 * Where a driver's subscription stands. ACTIVE: paid up to the end of its period (and renewed then when auto-renew is on).
 * BLOCKED_DUES: a charge was not taken because it would take the driver's dues over the organization's limit; it is tried again
 * until the dues allow it. EXPIRED: the period ended without a renewal (auto-renew off, the plan is gone, or the payment was refused).
 */
public enum SubscriptionStatus {
    ACTIVE, BLOCKED_DUES, EXPIRED
}
