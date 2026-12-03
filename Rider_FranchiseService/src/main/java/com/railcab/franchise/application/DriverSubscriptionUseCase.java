package com.railcab.franchise.application;

import java.time.Instant;
import java.util.List;

import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.subscription.BlockedReason;
import com.railcab.franchise.domain.subscription.DriverSubscription;
import com.railcab.franchise.domain.subscription.DriverSubscriptionPlan;
import com.railcab.franchise.domain.subscription.SubscriptionCharge;
import com.railcab.franchise.domain.subscription.SubscriptionStatus;

/**
 * A driver's subscription (D5, D11): the plans open to them, subscribing and switching plans, auto-renew, their charges, and whether
 * they may go online. Every call names the organization; the driver is the signed-in user (self-service) or named by an admin of the
 * same organization.
 */
public interface DriverSubscriptionUseCase {

    /**
     * What Dispatch asks before a driver goes online. {@code required}: the organization offers subscription plans (organizations
     * without plans are unaffected); {@code active}: the driver's subscription covers now; {@code blockedReason} why not.
     */
    record Status(boolean required, boolean active, Instant validUntil, BlockedReason blockedReason) {
    }

    /** The driver's own view: the status, the subscription, its current and next plan, and the last charge with its cashback. */
    record Overview(Status status, DriverSubscription subscription, DriverSubscriptionPlan plan, DriverSubscriptionPlan nextPlan,
                    SubscriptionCharge lastCharge) {
    }

    Status status(String tenantId, String driverUserId);

    Overview overview(String tenantId, String driverUserId);

    /** The plans the driver may choose: their franchise's plan per period where it has one, otherwise the organization's. */
    List<DriverSubscriptionPlan> plansFor(String tenantId, String driverUserId);

    /**
     * Subscribes the driver to {@code planId}. Without a subscription that covers now, the first period is charged at once (from
     * their earnings, the rest as dues) unless that takes the dues over the limit, in which case the subscription is BLOCKED_DUES. With
     * one, the new plan applies from the next renewal.
     */
    Overview subscribe(String tenantId, String driverUserId, String planId);

    Overview setAutoRenew(String tenantId, String driverUserId, boolean autoRenew);

    /** The driver's charges, latest first (an empty page when they never subscribed). */
    Paging.Result<SubscriptionCharge> history(String tenantId, String driverUserId, Paging.Query page);

    /** Admin: the organization's subscriptions; every filter is optional. */
    Paging.Result<DriverSubscription> list(String tenantId, SubscriptionStatus status, String franchiseId, String driverUserId,
                                           Paging.Query page);

    /** Admin: one subscription's charges (404 when it is not the organization's). */
    Paging.Result<SubscriptionCharge> charges(String tenantId, String subscriptionId, Paging.Query page);

    /** The names of the plans with these ids in the organization (for lists). */
    java.util.Map<String, DriverSubscriptionPlan> plansById(String tenantId, java.util.Collection<String> planIds);
}
