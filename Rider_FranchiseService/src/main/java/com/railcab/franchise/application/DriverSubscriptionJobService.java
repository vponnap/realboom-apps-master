package com.railcab.franchise.application;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.railcab.franchise.domain.subscription.BlockedReason;
import com.railcab.franchise.domain.subscription.CashbackStatus;
import com.railcab.franchise.domain.subscription.ChargeStatus;
import com.railcab.franchise.domain.subscription.DriverFranchiseLookup;
import com.railcab.franchise.domain.subscription.DriverSubscription;
import com.railcab.franchise.domain.subscription.DriverSubscriptionConstants;
import com.railcab.franchise.domain.subscription.DriverSubscriptionPlan;
import com.railcab.franchise.domain.subscription.DriverSubscriptionPlanStore;
import com.railcab.franchise.domain.subscription.DriverSubscriptionSettings;
import com.railcab.franchise.domain.subscription.DriverSubscriptionStore;
import com.railcab.franchise.domain.subscription.DriverWallet;
import com.railcab.franchise.domain.subscription.SubscriptionCharge;
import com.railcab.franchise.domain.subscription.SubscriptionPeriod;
import com.railcab.franchise.domain.subscription.SubscriptionReminderNotifier;
import com.railcab.franchise.domain.subscription.SubscriptionRules;
import com.railcab.franchise.domain.subscription.SubscriptionStatus;
import com.railcab.franchise.domain.commission.SaleRefusedException;
import com.railcab.franchise.domain.commission.WalletPosting;

/**
 * The scheduled work of driver subscriptions, safe on several instances: every step claims its rows under a lease, and every Wallet
 * call is idempotent on the charge's event id. A row whose step fails (Wallet down, anything unexpected) is released and tried on the
 * next run.
 * <ul>
 *   <li>{@link #renewDue()}: charges the next period of auto-renewing subscriptions whose period ended, and tries blocked ones again
 *       once their dues may allow it (D5, D11).</li>
 *   <li>{@link #creditDueCashback()}: the day after a charge, confirms a charge Wallet had only queued and credits its cashback,
 *       paid by the platform (D7).</li>
 *   <li>{@link #remindDue()}: tells drivers on a weekly or monthly plan the day before their period ends (a daily plan would be
 *       reminded every day, so it is not).</li>
 * </ul>
 */
@Service
public class DriverSubscriptionJobService {

    private static final Logger log = LoggerFactory.getLogger(DriverSubscriptionJobService.class);

    private final DriverSubscriptionStore store;
    private final DriverSubscriptionPlanStore plans;
    private final DriverFranchiseLookup franchises;
    private final DriverSubscriptionCharger charger;
    private final SaleJournalUseCase sales;
    private final DriverWallet wallet;
    private final SubscriptionReminderNotifier notifier;
    private final DriverSubscriptionSettings settings;
    private final Clock clock;

    public DriverSubscriptionJobService(DriverSubscriptionStore store, DriverSubscriptionPlanStore plans, DriverFranchiseLookup franchises,
                                        DriverSubscriptionCharger charger, SaleJournalUseCase sales, DriverWallet wallet,
                                        SubscriptionReminderNotifier notifier, DriverSubscriptionSettings settings, Clock clock) {
        this.store = store;
        this.plans = plans;
        this.franchises = franchises;
        this.charger = charger;
        this.sales = sales;
        this.wallet = wallet;
        this.notifier = notifier;
        this.settings = settings;
        this.clock = clock;
    }

    /** @return how many subscriptions were renewed (charged or queued) */
    public int renewDue() {
        Instant now = clock.instant();
        LocalDate today = SubscriptionRules.today(clock);
        List<DriverSubscription> due = store.claimRenewals(today, now.minus(settings.blockedRetry()), now, settings.lease(),
                settings.batchSize());
        int renewed = 0;
        for (DriverSubscription subscription : due) {
            try {
                if (renew(subscription, today)) {
                    renewed++;
                }
            } catch (RuntimeException e) {
                log.warn("franchise.driver-subscription.renewal-failed subscription={} reason={}", subscription.id(), e.getMessage());
                store.release(subscription.tenantId(), subscription.id());
            }
        }
        return renewed;
    }

    private boolean renew(DriverSubscription subscription, LocalDate today) {
        Instant now = clock.instant();
        String tenantId = subscription.tenantId();
        String franchiseId = franchises.franchiseOf(tenantId, subscription.driverUserId()).orElse(null);
        Optional<DriverSubscriptionPlan> plan = renewalPlan(subscription, franchiseId, today);
        if (plan.isEmpty()) {
            update(subscription.stopped(SubscriptionStatus.EXPIRED, BlockedReason.PLAN_UNAVAILABLE, now));
            return false;
        }
        DriverSubscription switched = subscription.switchingTo(plan.get().id(), now);
        DriverSubscriptionCharger.Result result = charger.charge(switched, plan.get(), franchiseId,
                SubscriptionRules.nextPeriodStart(subscription, today));
        DriverSubscription after = DriverSubscriptionService.apply(switched, plan.get(), franchiseId, result, now);
        update(after);
        return after.status() == SubscriptionStatus.ACTIVE;
    }

    /**
     * The plan the renewal charges: the one the driver chose if it is still open to them, else the plan open to them for the same
     * period (their franchise or organization changed it), else none.
     */
    private Optional<DriverSubscriptionPlan> renewalPlan(DriverSubscription subscription, String franchiseId, LocalDate today) {
        List<DriverSubscriptionPlan> inForce = plans.inForce(subscription.tenantId(), today);
        Optional<DriverSubscriptionPlan> chosen = SubscriptionRules.openPlan(inForce, franchiseId, subscription.renewalPlanId());
        if (chosen.isPresent()) {
            return chosen;
        }
        Optional<SubscriptionPeriod> period = plans.find(subscription.tenantId(), subscription.renewalPlanId())
                .map(DriverSubscriptionPlan::period);
        return period.flatMap(p -> SubscriptionRules.plansFor(inForce, franchiseId).stream().filter(o -> o.period() == p).findFirst());
    }

    private void update(DriverSubscription subscription) {
        if (!store.update(subscription)) {
            // the driver changed it meanwhile: the next run looks at it again
            log.info("franchise.driver-subscription.renewal-stale subscription={}", subscription.id());
            store.release(subscription.tenantId(), subscription.id());
        }
    }

    /** @return how many cashbacks were credited */
    public int creditDueCashback() {
        List<SubscriptionCharge> due = store.claimCashbacks(SubscriptionRules.today(clock), clock.instant(), settings.lease(),
                settings.batchSize());
        int credited = 0;
        for (SubscriptionCharge charge : due) {
            try {
                if (credit(charge)) {
                    credited++;
                }
            } catch (RuntimeException e) {
                log.warn("franchise.driver-subscription.cashback-failed charge={} reason={}", charge.id(), e.getMessage());
                store.releaseCharge(charge.tenantId(), charge.id());
            }
        }
        return credited;
    }

    private boolean credit(SubscriptionCharge charge) {
        SubscriptionCharge confirmed = charge;
        if (charge.status() == ChargeStatus.QUEUED) {
            Optional<SubscriptionCharge> booked = confirm(charge);
            if (booked.isEmpty()) {
                return false;
            }
            confirmed = booked.get();
            if (confirmed.status() != ChargeStatus.CHARGED) {
                return false;
            }
        }
        wallet.creditCashback(confirmed.tenantId(), DriverSubscriptionConstants.VERTICAL, confirmed.driverUserId(),
                confirmed.cashbackAmount(), confirmed.currency(), confirmed.cashbackEventId());
        store.updateCharge(new SubscriptionCharge(confirmed.id(), confirmed.tenantId(), confirmed.subscriptionId(), confirmed.driverUserId(),
                confirmed.franchiseId(), confirmed.planId(), confirmed.periodStart(), confirmed.periodEnd(), confirmed.amount(),
                confirmed.currency(), confirmed.cashbackAmount(), confirmed.eventId(), confirmed.status(), confirmed.cashbackDueOn(),
                CashbackStatus.CREDITED, clock.instant(), confirmed.createdAt(), confirmed.chargedAt()));
        return true;
    }

    /**
     * Books a charge Wallet had only queued (idempotent: booked once). Empty when Wallet still cannot be reached (the charge is
     * released and tried again); a FAILED charge (with no cashback) when Wallet refused it.
     */
    private Optional<SubscriptionCharge> confirm(SubscriptionCharge charge) {
        try {
            SaleJournalUseCase.Outcome outcome = sales.book(charge.tenantId(), charge.eventId(), DriverSubscriptionConstants.VERTICAL,
                    DriverSubscriptionConstants.EVENT_TYPE, WalletPosting.SaleSource.EARNINGS, charge.driverUserId());
            if (outcome == SaleJournalUseCase.Outcome.QUEUED) {
                store.releaseCharge(charge.tenantId(), charge.id());
                return Optional.empty();
            }
            ChargeStatus status = outcome == SaleJournalUseCase.Outcome.BOOKED ? ChargeStatus.CHARGED : ChargeStatus.FAILED;
            return Optional.of(changed(charge, status));
        } catch (SaleRefusedException e) {
            return Optional.of(changed(charge, ChargeStatus.FAILED));
        }
    }

    private SubscriptionCharge changed(SubscriptionCharge c, ChargeStatus status) {
        boolean charged = status == ChargeStatus.CHARGED;
        SubscriptionCharge next = new SubscriptionCharge(c.id(), c.tenantId(), c.subscriptionId(), c.driverUserId(), c.franchiseId(),
                c.planId(), c.periodStart(), c.periodEnd(), c.amount(), c.currency(), c.cashbackAmount(), c.eventId(), status,
                c.cashbackDueOn(), charged ? c.cashbackStatus() : CashbackStatus.NONE, null, c.createdAt(),
                charged ? clock.instant() : c.chargedAt());
        if (!charged) {
            log.warn("franchise.driver-subscription.queued-charge-refused charge={} event={}", c.id(), c.eventId());
            store.updateCharge(next);
        }
        return next;
    }

    /** @return how many reminders were sent */
    public int remindDue() {
        LocalDate tomorrow = SubscriptionRules.today(clock).plusDays(1);
        List<DriverSubscription> due = store.claimReminders(tomorrow, clock.instant(), settings.lease(), settings.batchSize());
        int sent = 0;
        for (DriverSubscription subscription : due) {
            try {
                Optional<DriverSubscriptionPlan> plan = plans.find(subscription.tenantId(), subscription.renewalPlanId());
                boolean daily = plan.map(p -> p.period() == SubscriptionPeriod.DAILY).orElse(true);
                if (!daily) {
                    notifier.periodEnding(subscription, plan.get());
                    sent++;
                }
                update(subscription.reminded(subscription.currentPeriodEnd(), clock.instant()));
            } catch (RuntimeException e) {
                log.warn("franchise.driver-subscription.reminder-failed subscription={} reason={}", subscription.id(), e.getMessage());
                store.release(subscription.tenantId(), subscription.id());
            }
        }
        return sent;
    }
}
