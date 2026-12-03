package com.railcab.franchise.domain.subscription;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import com.railcab.franchise.domain.Paging;

/**
 * Port: drivers' subscriptions and their charges. Every call that names one row names its organization too. The claim methods are
 * for the jobs (all organizations): each takes a lease on the rows it returns, so two instances never work on the same row; saving
 * a row or {@code release} ends the lease.
 */
public interface DriverSubscriptionStore {

    Optional<DriverSubscription> find(String tenantId, String driverUserId);

    Optional<DriverSubscription> findById(String tenantId, String subscriptionId);

    /** Stores a new subscription; false when the driver already has one in the organization. */
    boolean insert(DriverSubscription subscription);

    /** Stores the change when the stored version is the subscription's (and adds one to it), ending any lease; false when it was not. */
    boolean update(DriverSubscription subscription);

    /** Ends the lease on the subscription without changing it. */
    void release(String tenantId, String subscriptionId);

    /** One page of the organization's subscriptions, latest change first; each filter is optional. */
    Paging.Result<DriverSubscription> list(String tenantId, SubscriptionStatus status, String franchiseId, String driverUserId,
                                           Paging.Query page);

    /**
     * Claims the subscriptions to charge: ACTIVE ones with auto-renew whose period ended on or before {@code today}, and BLOCKED_DUES
     * ones with auto-renew last tried before {@code blockedBefore}.
     */
    List<DriverSubscription> claimRenewals(LocalDate today, Instant blockedBefore, Instant now, Duration lease, int max);

    /** Claims the ACTIVE subscriptions whose period ends on {@code periodEnd} and whose reminder for it was not sent. */
    List<DriverSubscription> claimReminders(LocalDate periodEnd, Instant now, Duration lease, int max);

    Optional<SubscriptionCharge> findCharge(String tenantId, String subscriptionId, LocalDate periodStart);

    /** Stores a new charge; false when the period was charged already. */
    boolean insertCharge(SubscriptionCharge charge);

    /** Stores the charge's status and cashback, ending any lease. */
    void updateCharge(SubscriptionCharge charge);

    /** Ends the lease on the charge without changing it. */
    void releaseCharge(String tenantId, String chargeId);

    /** One page of a subscription's charges, latest period first. */
    Paging.Result<SubscriptionCharge> charges(String tenantId, String subscriptionId, Paging.Query page);

    /** Claims the charges whose cashback is PENDING and due on or before {@code today}. */
    List<SubscriptionCharge> claimCashbacks(LocalDate today, Instant now, Duration lease, int max);
}
