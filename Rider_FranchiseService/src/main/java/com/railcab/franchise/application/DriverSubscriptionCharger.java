package com.railcab.franchise.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.railcab.franchise.application.CommissionLedgerUseCase.PostCommand;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.FranchiseStore;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.LedgerEntry;
import com.railcab.franchise.domain.commission.LedgerStore;
import com.railcab.franchise.domain.commission.SaleRefusedException;
import com.railcab.franchise.domain.commission.WalletPosting;
import com.railcab.franchise.domain.subscription.CashbackStatus;
import com.railcab.franchise.domain.subscription.ChargeStatus;
import com.railcab.franchise.domain.subscription.DriverSubscription;
import com.railcab.franchise.domain.subscription.DriverSubscriptionConstants;
import com.railcab.franchise.domain.subscription.DriverSubscriptionPlan;
import com.railcab.franchise.domain.subscription.DriverSubscriptionSettings;
import com.railcab.franchise.domain.subscription.DriverSubscriptionStore;
import com.railcab.franchise.domain.subscription.DriverWallet;
import com.railcab.franchise.domain.subscription.SubscriptionCharge;
import com.railcab.franchise.domain.subscription.SubscriptionRules;

/**
 * Charges one period of a driver subscription (D6, D8): the price is posted to the commission ledger as event DRIVER_SUBSCRIPTION
 * (shared OWNER + PLATFORM by the plan in force for the driver's franchise; a company-run driver, or a franchise with no plan for the
 * event, gives it all to the PLATFORM) and booked in Wallet as one sale paid from the driver's earnings (source EARNINGS: what the
 * earnings do not cover becomes dues). A charge that would take the dues over the organization's limit is not taken.
 *
 * <p>Idempotent per period: the charge row is unique per subscription and period start and its event id is
 * {@code driver-subscription:<subscriptionId>:<periodStart>}; the ledger and Wallet both key on it, so a charge interrupted halfway is
 * finished by the next attempt and never taken twice. No transaction is held across the Wallet calls.
 */
@Component
public class DriverSubscriptionCharger {

    private static final Logger log = LoggerFactory.getLogger(DriverSubscriptionCharger.class);

    /** What became of the charge. */
    public enum Outcome {
        /** Wallet booked it (now or before). */
        CHARGED,
        /** Posted, Wallet unreachable: the sale outbox books it later. The period counts as paid. */
        QUEUED,
        /** Not taken: the dues would go over the limit. */
        BLOCKED_DUES,
        /** Wallet refused it for good. */
        REFUSED
    }

    /** The outcome and the charge row (null when nothing was charged). */
    public record Result(Outcome outcome, SubscriptionCharge charge) {
    }

    private final DriverSubscriptionStore store;
    private final DriverWallet wallet;
    private final CommissionLedgerUseCase commissions;
    private final LedgerStore ledger;
    private final SaleJournalUseCase sales;
    private final FranchiseStore franchises;
    private final DriverSubscriptionSettings settings;
    private final Clock clock;

    public DriverSubscriptionCharger(DriverSubscriptionStore store, DriverWallet wallet, CommissionLedgerUseCase commissions, LedgerStore ledger,
                                     SaleJournalUseCase sales, FranchiseStore franchises, DriverSubscriptionSettings settings,
                                     Clock clock) {
        this.store = store;
        this.wallet = wallet;
        this.commissions = commissions;
        this.ledger = ledger;
        this.sales = sales;
        this.franchises = franchises;
        this.settings = settings;
        this.clock = clock;
    }

    /**
     * Charges the period starting on {@code periodStart} on {@code plan}.
     *
     * @param franchiseId the driver's franchise now (null: company-run)
     * @throws com.railcab.resilient.DownstreamUnavailableException when Wallet cannot tell the driver's balance; nothing was charged
     */
    public Result charge(DriverSubscription subscription, DriverSubscriptionPlan plan, String franchiseId, LocalDate periodStart) {
        if (!settings.salesJournalEnabled()) {
            throw FranchiseException.conflict("Subscriptions cannot be charged while the sales journal is switched off");
        }
        String tenantId = subscription.tenantId();
        Optional<SubscriptionCharge> existing = store.findCharge(tenantId, subscription.id(), periodStart);
        if (existing.isPresent()) {
            return resume(existing.get());
        }
        DriverWallet.Balance balance = wallet.balance(tenantId, subscription.driverUserId());
        BigDecimal duesAfter = SubscriptionRules.duesAfter(balance.earnings(), balance.dues(), plan.price());
        if (duesAfter.compareTo(settings.duesLimit(tenantId)) > 0) {
            log.info("franchise.driver-subscription.blocked-dues subscription={} dues={} limit={}", subscription.id(), balance.dues(),
                    settings.duesLimit(tenantId));
            return new Result(Outcome.BLOCKED_DUES, null);
        }
        BigDecimal cashback = SubscriptionRules.cashback(plan.price(), plan.cashbackPercent());
        SubscriptionCharge charge = new SubscriptionCharge(UUID.randomUUID().toString(), tenantId, subscription.id(),
                subscription.driverUserId(), franchiseId, plan.id(), periodStart, plan.period().endOf(periodStart), plan.price(),
                plan.currency(), cashback, SubscriptionRules.chargeEventId(subscription.id(), periodStart), ChargeStatus.QUEUED,
                periodStart.plusDays(1), cashback.signum() > 0 ? CashbackStatus.PENDING : CashbackStatus.NONE, null, clock.instant(), null);
        if (!store.insertCharge(charge)) {
            // another instance charged the same period at the same moment: finish that one
            return resume(store.findCharge(tenantId, subscription.id(), periodStart).orElseThrow(
                    () -> new IllegalStateException("The charge of " + subscription.id() + " for " + periodStart + " vanished")));
        }
        return book(charge);
    }

    /** Finishes a charge another attempt started: a booked one is done, a queued one is posted and booked again (both idempotent). */
    private Result resume(SubscriptionCharge charge) {
        return switch (charge.status()) {
            case CHARGED -> new Result(Outcome.CHARGED, charge);
            case FAILED -> new Result(Outcome.REFUSED, charge);
            case QUEUED -> book(charge);
        };
    }

    /** Posts the charge to the ledger and books it in Wallet; records the outcome on the charge row. */
    Result book(SubscriptionCharge charge) {
        postToLedger(charge);
        try {
            SaleJournalUseCase.Outcome outcome = sales.book(charge.tenantId(), charge.eventId(), DriverSubscriptionConstants.VERTICAL,
                    DriverSubscriptionConstants.EVENT_TYPE, WalletPosting.SaleSource.EARNINGS, charge.driverUserId());
            return switch (outcome) {
                case BOOKED -> {
                    SubscriptionCharge booked = withStatus(charge, ChargeStatus.CHARGED, charge.cashbackStatus());
                    store.updateCharge(booked);
                    yield new Result(Outcome.CHARGED, booked);
                }
                case QUEUED -> new Result(Outcome.QUEUED, charge);
                case REVERSED -> refused(charge, "REVERSED");
            };
        } catch (SaleRefusedException e) {
            return refused(charge, e.walletErrorCode());
        }
    }

    private Result refused(SubscriptionCharge charge, String why) {
        log.warn("franchise.driver-subscription.refused subscription={} event={} reason={}", charge.subscriptionId(), charge.eventId(), why);
        SubscriptionCharge failed = withStatus(charge, ChargeStatus.FAILED, CashbackStatus.NONE);
        store.updateCharge(failed);
        return new Result(Outcome.REFUSED, failed);
    }

    private SubscriptionCharge withStatus(SubscriptionCharge c, ChargeStatus status, CashbackStatus cashback) {
        return new SubscriptionCharge(c.id(), c.tenantId(), c.subscriptionId(), c.driverUserId(), c.franchiseId(), c.planId(), c.periodStart(),
                c.periodEnd(), c.amount(), c.currency(), c.cashbackAmount(), c.eventId(), status, c.cashbackDueOn(), cashback,
                c.cashbackCreditedAt(), c.createdAt(), status == ChargeStatus.CHARGED ? clock.instant() : c.chargedAt());
    }

    /**
     * The ledger entries of the charge: shared by the franchise's commission plan for the event (owner = the franchise's owner), or
     * all to the PLATFORM when the driver is company-run, the franchise is gone or no plan applies. Posting twice stores nothing new.
     */
    private void postToLedger(SubscriptionCharge charge) {
        Optional<FranchiseView> franchise = charge.franchiseId() == null ? Optional.empty()
                : franchises.find(charge.tenantId(), charge.franchiseId());
        if (franchise.isPresent()) {
            try {
                commissions.post(new PostCommand(charge.tenantId(), franchise.get().unitId(), charge.eventId(),
                        DriverSubscriptionConstants.EVENT_TYPE, DriverSubscriptionConstants.VERTICAL, charge.amount(), charge.currency(),
                        charge.periodStart(), Map.of(CommissionParty.OWNER, franchise.get().ownerUserId()), 0, null, true));
                return;
            } catch (FranchiseException e) {
                if (e.kind() != FranchiseException.Kind.NOT_FOUND) {
                    throw e;
                }
                log.info("franchise.driver-subscription.no-plan franchise={} event={}: the platform takes it all", charge.franchiseId(),
                        charge.eventId());
            }
        }
        ledger.append(new LedgerEntry(UUID.randomUUID().toString(), charge.tenantId(), franchise.map(FranchiseView::unitId).orElse(null),
                charge.eventId(), DriverSubscriptionConstants.EVENT_TYPE, CommissionParty.PLATFORM, CommissionParty.PLATFORM.name(),
                charge.amount(), charge.currency(), DriverSubscriptionConstants.PLATFORM_FALLBACK_PLAN_ID,
                DriverSubscriptionConstants.PLATFORM_FALLBACK_PLAN_VERSION, clock.instant(), null));
    }
}
