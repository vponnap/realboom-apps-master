package com.railcab.franchise.application;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.subscription.BlockedReason;
import com.railcab.franchise.domain.subscription.DriverFranchiseLookup;
import com.railcab.franchise.domain.subscription.DriverSubscription;
import com.railcab.franchise.domain.subscription.DriverSubscriptionPlan;
import com.railcab.franchise.domain.subscription.DriverSubscriptionPlanStore;
import com.railcab.franchise.domain.subscription.DriverSubscriptionSettings;
import com.railcab.franchise.domain.subscription.DriverSubscriptionStore;
import com.railcab.franchise.domain.subscription.SubscriptionCharge;
import com.railcab.franchise.domain.subscription.SubscriptionRules;
import com.railcab.franchise.domain.subscription.SubscriptionStatus;

/**
 * Drivers' subscriptions (D5, D6, D11). The plans a driver sees and may choose are those in force today for their franchise (from the
 * DRIVER membership) and organization, the franchise's plan replacing the organization's of the same period. A first subscription,
 * or one that lapsed, is charged at once through {@link DriverSubscriptionCharger}; an active one switches plan at its next renewal.
 * All reads and writes are confined to the organization given.
 */
@Service
public class DriverSubscriptionService implements DriverSubscriptionUseCase {

    private final DriverSubscriptionStore store;
    private final DriverSubscriptionPlanStore plans;
    private final DriverFranchiseLookup franchises;
    private final DriverSubscriptionCharger charger;
    private final DriverSubscriptionSettings settings;
    private final Clock clock;

    public DriverSubscriptionService(DriverSubscriptionStore store, DriverSubscriptionPlanStore plans, DriverFranchiseLookup franchises,
                                     DriverSubscriptionCharger charger, DriverSubscriptionSettings settings, Clock clock) {
        this.store = store;
        this.plans = plans;
        this.franchises = franchises;
        this.charger = charger;
        this.settings = settings;
        this.clock = clock;
    }

    @Override
    public Status status(String tenantId, String driverUserId) {
        DriverSubscription subscription = store.find(tenantId, required(driverUserId)).orElse(null);
        return status(tenantId, subscription);
    }

    private Status status(String tenantId, DriverSubscription subscription) {
        boolean required = !plans.inForce(tenantId, SubscriptionRules.today(clock)).isEmpty();
        boolean active = SubscriptionRules.active(subscription, clock.instant(), settings.renewalGrace());
        Instant validUntil = subscription == null ? null : SubscriptionRules.validUntil(subscription.currentPeriodEnd());
        return new Status(required, active, validUntil, SubscriptionRules.reason(subscription, active));
    }

    @Override
    public Overview overview(String tenantId, String driverUserId) {
        DriverSubscription subscription = store.find(tenantId, required(driverUserId)).orElse(null);
        return overview(tenantId, subscription);
    }

    private Overview overview(String tenantId, DriverSubscription subscription) {
        if (subscription == null) {
            return new Overview(status(tenantId, (DriverSubscription) null), null, null, null, null);
        }
        Map<String, DriverSubscriptionPlan> byId = plansById(tenantId, subscription.nextPlanId() == null
                ? List.of(subscription.planId()) : List.of(subscription.planId(), subscription.nextPlanId()));
        SubscriptionCharge last = store.charges(tenantId, subscription.id(), new Paging.Query(0, 1)).items().stream().findFirst().orElse(null);
        return new Overview(status(tenantId, subscription), subscription, byId.get(subscription.planId()),
                subscription.nextPlanId() == null ? null : byId.get(subscription.nextPlanId()), last);
    }

    @Override
    public List<DriverSubscriptionPlan> plansFor(String tenantId, String driverUserId) {
        String franchiseId = franchises.franchiseOf(tenantId, required(driverUserId)).orElse(null);
        return SubscriptionRules.plansFor(plans.inForce(tenantId, SubscriptionRules.today(clock)), franchiseId);
    }

    @Override
    public Overview subscribe(String tenantId, String driverUserId, String planId) {
        String driver = required(driverUserId);
        if (planId == null || planId.isBlank()) {
            throw FranchiseException.invalid("The plan is required");
        }
        LocalDate today = SubscriptionRules.today(clock);
        String franchiseId = franchises.franchiseOf(tenantId, driver).orElse(null);
        DriverSubscriptionPlan plan = SubscriptionRules.openPlan(plans.inForce(tenantId, today), franchiseId, planId.trim())
                .orElseThrow(() -> FranchiseException.notFound("This plan is not open to you: " + planId));
        Instant now = clock.instant();
        DriverSubscription subscription = store.find(tenantId, driver).orElseGet(() -> create(tenantId, driver, franchiseId, plan, now));
        if (SubscriptionRules.active(subscription, now, settings.renewalGrace())) {
            return save(tenantId, subscription.switchingTo(plan.id(), now));
        }
        DriverSubscriptionCharger.Result result = charger.charge(subscription.switchingTo(plan.id(), now), plan, franchiseId,
                SubscriptionRules.nextPeriodStart(subscription, today));
        return save(tenantId, apply(subscription.switchingTo(plan.id(), now), plan, franchiseId, result, now));
    }

    /**
     * The subscription after a charge: paid for the charged period (also when Wallet only queued it), BLOCKED_DUES, or EXPIRED when
     * Wallet refused. Shared with the renewal job.
     */
    static DriverSubscription apply(DriverSubscription subscription, DriverSubscriptionPlan plan, String franchiseId,
                                    DriverSubscriptionCharger.Result result, Instant now) {
        return switch (result.outcome()) {
            case CHARGED, QUEUED -> subscription.paid(plan.id(), franchiseId, result.charge().periodStart(), result.charge().periodEnd(), now);
            case BLOCKED_DUES -> subscription.stopped(SubscriptionStatus.BLOCKED_DUES, BlockedReason.DUES_LIMIT, now);
            case REFUSED -> subscription.stopped(SubscriptionStatus.EXPIRED, BlockedReason.PAYMENT_REFUSED, now);
        };
    }

    private DriverSubscription create(String tenantId, String driver, String franchiseId, DriverSubscriptionPlan plan, Instant now) {
        DriverSubscription fresh = new DriverSubscription(UUID.randomUUID().toString(), tenantId, driver, franchiseId, plan.id(), null,
                SubscriptionStatus.EXPIRED, true, null, null, BlockedReason.NO_SUBSCRIPTION, null, 0, now, now);
        if (store.insert(fresh)) {
            return fresh;
        }
        // the driver subscribed twice at the same moment: use the one stored first
        return store.find(tenantId, driver).orElseThrow(() -> new IllegalStateException("The subscription of " + driver + " vanished"));
    }

    private Overview save(String tenantId, DriverSubscription subscription) {
        if (!store.update(subscription)) {
            throw FranchiseException.conflict("Your subscription was changed at the same moment; reload it and try again");
        }
        return overview(tenantId, store.findById(tenantId, subscription.id()).orElse(subscription));
    }

    @Override
    public Overview setAutoRenew(String tenantId, String driverUserId, boolean autoRenew) {
        DriverSubscription subscription = store.find(tenantId, required(driverUserId))
                .orElseThrow(() -> FranchiseException.notFound("You have no subscription"));
        return save(tenantId, subscription.withAutoRenew(autoRenew, clock.instant()));
    }

    @Override
    public Paging.Result<SubscriptionCharge> history(String tenantId, String driverUserId, Paging.Query page) {
        return store.find(tenantId, required(driverUserId)).map(s -> store.charges(tenantId, s.id(), page))
                .orElseGet(() -> new Paging.Result<>(List.of(), page.page(), page.size(), 0));
    }

    @Override
    public Paging.Result<DriverSubscription> list(String tenantId, SubscriptionStatus status, String franchiseId, String driverUserId,
                                                  Paging.Query page) {
        return store.list(tenantId, status, blankToNull(franchiseId), blankToNull(driverUserId), page);
    }

    @Override
    public Paging.Result<SubscriptionCharge> charges(String tenantId, String subscriptionId, Paging.Query page) {
        DriverSubscription subscription = store.findById(tenantId, subscriptionId)
                .orElseThrow(() -> FranchiseException.notFound("Subscription not found: " + subscriptionId));
        return store.charges(tenantId, subscription.id(), page);
    }

    @Override
    public Map<String, DriverSubscriptionPlan> plansById(String tenantId, Collection<String> planIds) {
        if (planIds.isEmpty()) {
            return Map.of();
        }
        return plans.findAll(tenantId, planIds).stream().collect(Collectors.toMap(DriverSubscriptionPlan::id, Function.identity()));
    }

    private static String required(String driverUserId) {
        if (driverUserId == null || driverUserId.isBlank()) {
            throw FranchiseException.invalid("The driver is required");
        }
        return driverUserId.trim();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
