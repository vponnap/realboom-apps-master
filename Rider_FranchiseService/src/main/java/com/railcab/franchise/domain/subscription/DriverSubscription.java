package com.railcab.franchise.domain.subscription;

import java.time.Instant;
import java.time.LocalDate;

/**
 * A driver's subscription in one organization (one per driver). {@code currentPeriodStart}/{@code currentPeriodEnd} is the period
 * paid for (the end is the first day not covered); {@code nextPlanId} is the plan the driver switched to, used from the next
 * renewal; {@code franchiseId} is the driver's franchise when the period was charged (null: company-run).
 */
public record DriverSubscription(String id, String tenantId, String driverUserId, String franchiseId, String planId, String nextPlanId,
                                 SubscriptionStatus status, boolean autoRenew, LocalDate currentPeriodStart, LocalDate currentPeriodEnd,
                                 BlockedReason blockedReason, LocalDate reminderSentFor, long version, Instant createdAt,
                                 Instant updatedAt) {

    /** @return the plan the next charge uses */
    public String renewalPlanId() {
        return nextPlanId != null ? nextPlanId : planId;
    }

    /** A copy with a newly paid period on {@code plan}: ACTIVE, nothing blocked, the switch done. */
    public DriverSubscription paid(String plan, String franchise, LocalDate start, LocalDate end, Instant at) {
        return new DriverSubscription(id, tenantId, driverUserId, franchise, plan, null, SubscriptionStatus.ACTIVE, autoRenew, start, end,
                null, reminderSentFor, version, createdAt, at);
    }

    /** A copy that is not active, for {@code reason}. */
    public DriverSubscription stopped(SubscriptionStatus newStatus, BlockedReason reason, Instant at) {
        return new DriverSubscription(id, tenantId, driverUserId, franchiseId, planId, nextPlanId, newStatus, autoRenew, currentPeriodStart,
                currentPeriodEnd, reason, reminderSentFor, version, createdAt, at);
    }

    /** A copy that charges {@code plan} next time (no switch when it is the current plan). */
    public DriverSubscription switchingTo(String plan, Instant at) {
        return new DriverSubscription(id, tenantId, driverUserId, franchiseId, planId, plan.equals(planId) ? null : plan, status, autoRenew,
                currentPeriodStart, currentPeriodEnd, blockedReason, reminderSentFor, version, createdAt, at);
    }

    /** A copy with auto-renew switched on or off. */
    public DriverSubscription withAutoRenew(boolean renew, Instant at) {
        return new DriverSubscription(id, tenantId, driverUserId, franchiseId, planId, nextPlanId, status, renew, currentPeriodStart,
                currentPeriodEnd, blockedReason, reminderSentFor, version, createdAt, at);
    }

    /** A copy that remembers the reminder for the period ending on {@code end} was sent. */
    public DriverSubscription reminded(LocalDate end, Instant at) {
        return new DriverSubscription(id, tenantId, driverUserId, franchiseId, planId, nextPlanId, status, autoRenew, currentPeriodStart,
                currentPeriodEnd, blockedReason, end, version, createdAt, at);
    }
}
