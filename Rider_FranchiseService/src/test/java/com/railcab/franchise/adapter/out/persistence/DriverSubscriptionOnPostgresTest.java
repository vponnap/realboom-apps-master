package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;

import com.railcab.franchise.application.CommissionLedgerUseCase;
import com.railcab.franchise.application.DriverSubscriptionCharger;
import com.railcab.franchise.application.DriverSubscriptionJobService;
import com.railcab.franchise.application.DriverSubscriptionPlanService;
import com.railcab.franchise.application.DriverSubscriptionPlanUseCase;
import com.railcab.franchise.application.DriverSubscriptionService;
import com.railcab.franchise.application.DriverSubscriptionUseCase;
import com.railcab.franchise.application.SaleJournalUseCase;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.LedgerEntry;
import com.railcab.franchise.domain.commission.SaleRefusedException;
import com.railcab.franchise.domain.commission.WalletPosting;
import com.railcab.franchise.domain.subscription.BlockedReason;
import com.railcab.franchise.domain.subscription.CashbackStatus;
import com.railcab.franchise.domain.subscription.ChargeStatus;
import com.railcab.franchise.domain.subscription.DriverSubscription;
import com.railcab.franchise.domain.subscription.DriverSubscriptionPlan;
import com.railcab.franchise.domain.subscription.DriverSubscriptionSettings;
import com.railcab.franchise.domain.subscription.DriverWallet;
import com.railcab.franchise.domain.subscription.SubscriptionCharge;
import com.railcab.franchise.domain.subscription.SubscriptionPeriod;
import com.railcab.franchise.domain.subscription.SubscriptionReminderNotifier;
import com.railcab.franchise.domain.subscription.SubscriptionStatus;
import com.railcab.franchise.support.PostgresTestDatabase;
import com.railcab.resilient.DownstreamUnavailableException;

/**
 * Driver subscriptions on a real PostgreSQL (V32): plans by scope, subscribing and its charge, the dues limit, renewals, cashback,
 * reminders, idempotency per period and organization isolation. Wallet, the commission ledger and the sale journal are doubles; the
 * ledger store is the real one, so the platform-only fallback entry is checked in the table.
 */
class DriverSubscriptionOnPostgresTest {

    /** 2026-10-31 15:30 in Asia/Kolkata. */
    private static final Instant NOW = PostgresTestDatabase.NOW;
    private static final LocalDate TODAY = LocalDate.of(2026, 10, 31);
    private static final String ORG = "org-a";
    private static final String OTHER_ORG = "org-b";
    private static final String DRIVER = "drv-1";

    private PostgresTestDatabase db;
    private MovingClock clock;
    private JdbcDriverSubscriptionStore store;
    private JdbcDriverSubscriptionPlanStore planStore;
    private FakeWallet wallet;
    private CommissionLedgerUseCase commissions;
    private SaleJournalUseCase sales;
    private SubscriptionReminderNotifier notifier;
    private DriverSubscriptionPlanService plans;
    private DriverSubscriptionService subscriptions;
    private DriverSubscriptionJobService jobs;
    private DriverSubscriptionSettings settings;

    @BeforeEach
    void setUp() {
        db = PostgresTestDatabase.fresh();
        clock = new MovingClock(NOW);
        store = new JdbcDriverSubscriptionStore(db.jdbc());
        planStore = new JdbcDriverSubscriptionPlanStore(db.jdbc());
        wallet = new FakeWallet();
        commissions = mock(CommissionLedgerUseCase.class);
        sales = mock(SaleJournalUseCase.class);
        when(sales.book(anyString(), anyString(), anyString(), anyString(), any(), anyString())).thenReturn(SaleJournalUseCase.Outcome.BOOKED);
        notifier = mock(SubscriptionReminderNotifier.class);
        wire(settings(Map.of(), true));
        franchise("fr-1", ORG, "owner-1");
        franchise("fr-2", ORG, "owner-2");
    }

    private static DriverSubscriptionSettings settings(Map<String, BigDecimal> byTenant, boolean journal) {
        return new DriverSubscriptionSettings(new BigDecimal("300"), byTenant, Duration.ofHours(2), Duration.ofMinutes(30), 50,
                Duration.ofSeconds(120), journal);
    }

    private void wire(DriverSubscriptionSettings s) {
        settings = s;
        JdbcFranchiseStore franchises = new JdbcFranchiseStore(db.jdbc(), clock);
        JdbcDriverFranchiseLookup lookup = new JdbcDriverFranchiseLookup(db.jdbc());
        DriverSubscriptionCharger charger = new DriverSubscriptionCharger(store, wallet, commissions, new JdbcLedgerStore(db.jdbc()), sales,
                franchises, s, clock);
        plans = new DriverSubscriptionPlanService(planStore, franchises, clock);
        subscriptions = new DriverSubscriptionService(store, planStore, lookup, charger, s, clock);
        jobs = new DriverSubscriptionJobService(store, planStore, lookup, charger, sales, wallet, notifier, s, clock);
    }

    private void franchise(String id, String tenant, String owner) {
        db.jdbc().update("insert into franchise (id, tenant_id, code, owner_user_id, status, version, created_at, updated_at) "
                + "values (:id, :t, :id, :o, 'ACTIVE', 0, now(), now())", new MapSqlParameterSource("id", id).addValue("t", tenant).addValue("o", owner));
    }

    private void driverOf(String franchiseId, String driver) {
        db.jdbc().update("""
                insert into franchise_member (id, tenant_id, franchise_id, user_id, member_type, application_code, status, name, email, onboarded_at)
                values (:id, :t, :f, :u, 'DRIVER', 'BESTRIDE_RIDER_APP', 'ACTIVE', 'Ravi', 'ravi@example.com', now())""",
                new MapSqlParameterSource("id", "m-" + driver + "-" + franchiseId).addValue("t", ORG).addValue("f", franchiseId).addValue("u", driver));
    }

    private DriverSubscriptionPlan plan(String tenant, String franchiseId, SubscriptionPeriod period, String price) {
        return plans.create(tenant, "admin-1", new DriverSubscriptionPlanUseCase.Command(franchiseId, period + " plan", period,
                new BigDecimal(price), "INR", null, null, null, null, null));
    }

    private List<LedgerEntry> ledger(String eventId) {
        return new JdbcLedgerStore(db.jdbc()).entriesOfEvent(ORG, eventId);
    }

    // ---- plans ------------------------------------------------------------------------------------------------------------------

    @Test
    void plansAreKeptPerOrganizationWithDefaultsAndOptimisticVersions() {
        DriverSubscriptionPlan daily = plan(ORG, null, SubscriptionPeriod.DAILY, "100");
        plan(ORG, "fr-1", SubscriptionPeriod.WEEKLY, "600");

        assertThat(daily.cashbackPercent()).isEqualByComparingTo("50");
        assertThat(daily.effectiveFrom()).isEqualTo(TODAY);
        assertThat(daily.price()).isEqualByComparingTo("100.00");
        assertThat(plans.list(ORG, null, false)).hasSize(2);
        assertThat(plans.list(ORG, "fr-1", false)).extracting(DriverSubscriptionPlan::period).containsExactly(SubscriptionPeriod.WEEKLY);
        assertThat(plans.list(OTHER_ORG, null, true)).isEmpty();

        DriverSubscriptionPlan changed = plans.update(ORG, "admin-2", daily.id(), new DriverSubscriptionPlanUseCase.Command(null, "Daily",
                null, new BigDecimal("120"), null, new BigDecimal("40"), false, null, null, 0L));
        assertThat(changed.version()).isEqualTo(1);
        assertThat(planStore.find(ORG, daily.id()).orElseThrow()).satisfies(p -> {
            assertThat(p.price()).isEqualByComparingTo("120");
            assertThat(p.cashbackPercent()).isEqualByComparingTo("40");
            assertThat(p.active()).isFalse();
            assertThat(p.period()).isEqualTo(SubscriptionPeriod.DAILY);
        });
        assertThat(plans.list(ORG, null, false)).hasSize(1);
        assertThat(plans.list(ORG, null, true)).hasSize(2);

        assertThatThrownBy(() -> plans.update(ORG, "admin-2", daily.id(), new DriverSubscriptionPlanUseCase.Command(null, "Daily", null,
                new BigDecimal("120"), null, null, null, null, null, 0L)))
                .isInstanceOfSatisfying(FranchiseException.class, e -> assertThat(e.kind()).isEqualTo(FranchiseException.Kind.CONFLICT));
        assertThatThrownBy(() -> plans.update(OTHER_ORG, "admin-2", daily.id(), new DriverSubscriptionPlanUseCase.Command(null, "Daily", null,
                new BigDecimal("120"), null, null, null, null, null, 1L)))
                .isInstanceOfSatisfying(FranchiseException.class, e -> assertThat(e.kind()).isEqualTo(FranchiseException.Kind.NOT_FOUND));
    }

    @Test
    void aPlanForAFranchiseOfAnotherOrganizationOrWithBadValuesIsRefused() {
        franchise("fr-x", OTHER_ORG, "owner-x");
        assertThatThrownBy(() -> plan(ORG, "fr-x", SubscriptionPeriod.DAILY, "100"))
                .isInstanceOfSatisfying(FranchiseException.class, e -> assertThat(e.kind()).isEqualTo(FranchiseException.Kind.NOT_FOUND));
        assertThatThrownBy(() -> plan(ORG, null, SubscriptionPeriod.DAILY, "0")).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> plan(ORG, null, SubscriptionPeriod.DAILY, "10.001")).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> plans.create(ORG, "a", new DriverSubscriptionPlanUseCase.Command(null, "x", null, BigDecimal.TEN, "INR", null,
                null, null, null, null))).hasMessageContaining("period");
        assertThatThrownBy(() -> plans.create(ORG, "a", new DriverSubscriptionPlanUseCase.Command(null, " ", SubscriptionPeriod.DAILY,
                BigDecimal.TEN, "INR", null, null, null, null, null))).hasMessageContaining("name");
        assertThatThrownBy(() -> plans.create(ORG, "a", new DriverSubscriptionPlanUseCase.Command(null, "n".repeat(101), SubscriptionPeriod.DAILY,
                BigDecimal.TEN, "INR", null, null, null, null, null))).hasMessageContaining("longer");
        assertThatThrownBy(() -> plans.create(ORG, "a", new DriverSubscriptionPlanUseCase.Command(null, "x", SubscriptionPeriod.DAILY,
                BigDecimal.TEN, "rupees", null, null, null, null, null))).hasMessageContaining("currency");
        assertThatThrownBy(() -> plans.create(ORG, "a", new DriverSubscriptionPlanUseCase.Command(null, "x", SubscriptionPeriod.DAILY,
                BigDecimal.TEN, "INR", new BigDecimal("101"), null, null, null, null))).hasMessageContaining("cashback");
        assertThatThrownBy(() -> plans.create(ORG, "a", new DriverSubscriptionPlanUseCase.Command(null, "x", SubscriptionPeriod.DAILY,
                BigDecimal.TEN, "INR", null, null, TODAY, TODAY.minusDays(1), null))).hasMessageContaining("end before");
        assertThatThrownBy(() -> plans.update(ORG, "a", "nope", new DriverSubscriptionPlanUseCase.Command(null, "x", null, BigDecimal.TEN,
                null, null, null, null, null, null))).isInstanceOf(FranchiseException.class);
    }

    @Test
    void aDriverSeesTheirFranchisesPlanInPlaceOfTheOrganizationsForThatPeriod() {
        DriverSubscriptionPlan orgDaily = plan(ORG, null, SubscriptionPeriod.DAILY, "100");
        plan(ORG, null, SubscriptionPeriod.WEEKLY, "600");
        DriverSubscriptionPlan franchiseWeekly = plan(ORG, "fr-1", SubscriptionPeriod.WEEKLY, "500");
        plan(ORG, "fr-2", SubscriptionPeriod.MONTHLY, "2000");
        driverOf("fr-1", DRIVER);

        assertThat(subscriptions.plansFor(ORG, DRIVER)).extracting(DriverSubscriptionPlan::id)
                .containsExactlyInAnyOrder(orgDaily.id(), franchiseWeekly.id());
        assertThat(subscriptions.plansFor(ORG, "company-driver")).extracting(DriverSubscriptionPlan::franchiseId).containsOnlyNulls();
        assertThat(subscriptions.plansFor(OTHER_ORG, DRIVER)).isEmpty();
    }

    // ---- subscribing ------------------------------------------------------------------------------------------------------------

    @Test
    void aCompanyRunDriverPaysTheFirstDayAtOnceAndThePlatformTakesItAll() {
        DriverSubscriptionPlan daily = plan(ORG, null, SubscriptionPeriod.DAILY, "100");
        wallet.earnings = new BigDecimal("40");

        DriverSubscriptionUseCase.Overview me = subscriptions.subscribe(ORG, DRIVER, daily.id());

        String event = "driver-subscription:" + me.subscription().id() + ":2026-10-31";
        assertThat(me.status().active()).isTrue();
        assertThat(me.status().required()).isTrue();
        assertThat(me.status().validUntil()).isEqualTo(Instant.parse("2026-10-31T18:30:00Z"));
        assertThat(me.subscription().status()).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(me.subscription().currentPeriodEnd()).isEqualTo(TODAY.plusDays(1));
        assertThat(me.lastCharge()).satisfies(c -> {
            assertThat(c.eventId()).isEqualTo(event);
            assertThat(c.status()).isEqualTo(ChargeStatus.CHARGED);
            assertThat(c.cashbackAmount()).isEqualByComparingTo("50.00");
            assertThat(c.cashbackDueOn()).isEqualTo(TODAY.plusDays(1));
            assertThat(c.cashbackStatus()).isEqualTo(CashbackStatus.PENDING);
        });
        verify(sales).book(ORG, event, "BESTRIDE_RIDER_APP", "DRIVER_SUBSCRIPTION", WalletPosting.SaleSource.EARNINGS, DRIVER);
        verify(commissions, never()).post(any());
        assertThat(ledger(event)).singleElement().satisfies(e -> {
            assertThat(e.party()).isEqualTo(CommissionParty.PLATFORM);
            assertThat(e.amount()).isEqualByComparingTo("100");
            assertThat(e.franchiseId()).isNull();
            assertThat(e.planId()).isEqualTo("driver-subscription-platform");
        });
        assertThat(subscriptions.status(ORG, DRIVER).active()).isTrue();
        assertThat(subscriptions.status(OTHER_ORG, DRIVER)).satisfies(s -> {
            assertThat(s.required()).isFalse();
            assertThat(s.active()).isFalse();
            assertThat(s.blockedReason()).isEqualTo(BlockedReason.NO_SUBSCRIPTION);
        });
    }

    @Test
    void aFranchiseDriversChargeIsSharedByTheFranchisePlanWithTheOwner() {
        driverOf("fr-1", DRIVER);
        DriverSubscriptionPlan weekly = plan(ORG, "fr-1", SubscriptionPeriod.WEEKLY, "500");

        subscriptions.subscribe(ORG, DRIVER, weekly.id());

        ArgumentCaptor<CommissionLedgerUseCase.PostCommand> posted = ArgumentCaptor.forClass(CommissionLedgerUseCase.PostCommand.class);
        verify(commissions).post(posted.capture());
        assertThat(posted.getValue()).satisfies(c -> {
            assertThat(c.franchiseId()).isEqualTo("fr-1");
            assertThat(c.eventType()).isEqualTo("DRIVER_SUBSCRIPTION");
            assertThat(c.vertical()).isEqualTo("BESTRIDE_RIDER_APP");
            assertThat(c.gross()).isEqualByComparingTo("500");
            assertThat(c.partyRefs()).containsEntry(CommissionParty.OWNER, "owner-1");
            assertThat(c.occurredOn()).isEqualTo(TODAY);
        });
        assertThat(store.find(ORG, DRIVER).orElseThrow()).satisfies(s -> {
            assertThat(s.franchiseId()).isEqualTo("fr-1");
            assertThat(s.currentPeriodEnd()).isEqualTo(TODAY.plusWeeks(1));
        });
    }

    @Test
    void aFranchiseWithNoPlanForTheEventGivesItAllToThePlatformUnderTheFranchise() {
        driverOf("fr-1", DRIVER);
        DriverSubscriptionPlan daily = plan(ORG, null, SubscriptionPeriod.DAILY, "100");
        when(commissions.post(any())).thenThrow(FranchiseException.notFound("No commission plan"));

        DriverSubscriptionUseCase.Overview me = subscriptions.subscribe(ORG, DRIVER, daily.id());

        assertThat(ledger(me.lastCharge().eventId())).singleElement().satisfies(e -> {
            assertThat(e.party()).isEqualTo(CommissionParty.PLATFORM);
            assertThat(e.franchiseId()).isEqualTo("fr-1");
        });
        assertThat(me.status().active()).isTrue();
    }

    @Test
    void aLedgerFailureOtherThanNoPlanStopsTheCharge() {
        driverOf("fr-1", DRIVER);
        DriverSubscriptionPlan daily = plan(ORG, null, SubscriptionPeriod.DAILY, "100");
        when(commissions.post(any())).thenThrow(FranchiseException.invalid("bad plan"));

        assertThatThrownBy(() -> subscriptions.subscribe(ORG, DRIVER, daily.id())).hasMessageContaining("bad plan");
        verify(sales, never()).book(anyString(), anyString(), anyString(), anyString(), any(), anyString());
    }

    @Test
    void aChargeThatWouldTakeTheDuesOverTheLimitIsNotTaken() {
        DriverSubscriptionPlan daily = plan(ORG, null, SubscriptionPeriod.DAILY, "100");
        wallet.earnings = BigDecimal.ZERO;
        wallet.dues = new BigDecimal("250");

        DriverSubscriptionUseCase.Overview me = subscriptions.subscribe(ORG, DRIVER, daily.id());

        assertThat(me.subscription().status()).isEqualTo(SubscriptionStatus.BLOCKED_DUES);
        assertThat(me.status().blockedReason()).isEqualTo(BlockedReason.DUES_LIMIT);
        assertThat(me.status().active()).isFalse();
        assertThat(me.lastCharge()).isNull();
        verify(sales, never()).book(anyString(), anyString(), anyString(), anyString(), any(), anyString());

        // the organization's own, higher limit lets it through
        wire(settings(Map.of(ORG, new BigDecimal("500")), true));
        assertThat(subscriptions.subscribe(ORG, DRIVER, daily.id()).status().active()).isTrue();
    }

    @Test
    void anActiveDriverSwitchesPlanAtTheNextRenewalWithoutPayingAgain() {
        DriverSubscriptionPlan daily = plan(ORG, null, SubscriptionPeriod.DAILY, "100");
        DriverSubscriptionPlan weekly = plan(ORG, null, SubscriptionPeriod.WEEKLY, "600");
        subscriptions.subscribe(ORG, DRIVER, daily.id());

        DriverSubscriptionUseCase.Overview me = subscriptions.subscribe(ORG, DRIVER, weekly.id());

        assertThat(me.subscription().planId()).isEqualTo(daily.id());
        assertThat(me.nextPlan().id()).isEqualTo(weekly.id());
        verify(sales, times(1)).book(anyString(), anyString(), anyString(), anyString(), any(), anyString());

        clock.now = Instant.parse("2026-10-31T18:31:00Z"); // 1 November, 00:01 in Kolkata
        assertThat(jobs.renewDue()).isEqualTo(1);
        assertThat(store.find(ORG, DRIVER).orElseThrow()).satisfies(s -> {
            assertThat(s.planId()).isEqualTo(weekly.id());
            assertThat(s.nextPlanId()).isNull();
            assertThat(s.currentPeriodStart()).isEqualTo(TODAY.plusDays(1));
            assertThat(s.currentPeriodEnd()).isEqualTo(TODAY.plusDays(8));
        });
        assertThat(jobs.renewDue()).isZero();
    }

    @Test
    void aPlanNotOpenToTheDriverIsRefused() {
        DriverSubscriptionPlan other = plan(ORG, "fr-2", SubscriptionPeriod.DAILY, "100");
        driverOf("fr-1", DRIVER);

        assertThatThrownBy(() -> subscriptions.subscribe(ORG, DRIVER, other.id()))
                .isInstanceOfSatisfying(FranchiseException.class, e -> assertThat(e.kind()).isEqualTo(FranchiseException.Kind.NOT_FOUND));
        assertThatThrownBy(() -> subscriptions.subscribe(ORG, DRIVER, " ")).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> subscriptions.subscribe(ORG, " ", other.id())).isInstanceOf(FranchiseException.class);
    }

    @Test
    void aRefusedChargeLeavesTheSubscriptionExpiredWithNoCashback() {
        DriverSubscriptionPlan daily = plan(ORG, null, SubscriptionPeriod.DAILY, "100");
        when(sales.book(anyString(), anyString(), anyString(), anyString(), any(), anyString()))
                .thenThrow(new SaleRefusedException("ACCOUNT_FROZEN", "frozen"));

        DriverSubscriptionUseCase.Overview me = subscriptions.subscribe(ORG, DRIVER, daily.id());

        assertThat(me.subscription().status()).isEqualTo(SubscriptionStatus.EXPIRED);
        assertThat(me.status().blockedReason()).isEqualTo(BlockedReason.PAYMENT_REFUSED);
        assertThat(me.lastCharge().status()).isEqualTo(ChargeStatus.FAILED);
        assertThat(me.lastCharge().cashbackStatus()).isEqualTo(CashbackStatus.NONE);
        clock.now = clock.now.plus(Duration.ofDays(1));
        assertThat(jobs.creditDueCashback()).isZero();
    }

    @Test
    void whenWalletCannotTellTheBalanceNothingIsCharged() {
        DriverSubscriptionPlan daily = plan(ORG, null, SubscriptionPeriod.DAILY, "100");
        wallet.down = true;

        assertThatThrownBy(() -> subscriptions.subscribe(ORG, DRIVER, daily.id())).isInstanceOf(DownstreamUnavailableException.class);
        assertThat(subscriptions.history(ORG, DRIVER, new Paging.Query(0, 20)).items()).isEmpty();
        assertThat(subscriptions.status(ORG, DRIVER).active()).isFalse();
    }

    @Test
    void nothingIsChargedWhileTheSalesJournalIsOff() {
        DriverSubscriptionPlan daily = plan(ORG, null, SubscriptionPeriod.DAILY, "100");
        wire(settings(Map.of(), false));

        assertThatThrownBy(() -> subscriptions.subscribe(ORG, DRIVER, daily.id()))
                .isInstanceOfSatisfying(FranchiseException.class, e -> assertThat(e.kind()).isEqualTo(FranchiseException.Kind.CONFLICT));
    }

    // ---- jobs -------------------------------------------------------------------------------------------------------------------

    @Test
    void aQueuedChargeCountsAsPaidAndIsConfirmedBeforeItsCashbackIsCredited() {
        DriverSubscriptionPlan daily = plan(ORG, null, SubscriptionPeriod.DAILY, "100");
        when(sales.book(anyString(), anyString(), anyString(), anyString(), any(), anyString())).thenReturn(SaleJournalUseCase.Outcome.QUEUED);
        DriverSubscriptionUseCase.Overview me = subscriptions.subscribe(ORG, DRIVER, daily.id());
        assertThat(me.status().active()).isTrue();
        assertThat(me.lastCharge().status()).isEqualTo(ChargeStatus.QUEUED);

        assertThat(jobs.creditDueCashback()).isZero(); // not due before tomorrow
        clock.now = Instant.parse("2026-10-31T18:31:00Z");
        assertThat(jobs.creditDueCashback()).isZero(); // Wallet still queues it: tried again later
        assertThat(wallet.credits).isEmpty();

        when(sales.book(anyString(), anyString(), anyString(), anyString(), any(), anyString())).thenReturn(SaleJournalUseCase.Outcome.BOOKED);
        assertThat(jobs.creditDueCashback()).isEqualTo(1);
        assertThat(wallet.credits).containsExactly("driver-subscription-cashback:" + me.subscription().id() + ":2026-10-31=50.00");
        SubscriptionCharge charge = subscriptions.history(ORG, DRIVER, new Paging.Query(0, 20)).items().get(0);
        assertThat(charge.status()).isEqualTo(ChargeStatus.CHARGED);
        assertThat(charge.cashbackStatus()).isEqualTo(CashbackStatus.CREDITED);
        assertThat(charge.cashbackCreditedAt()).isEqualTo(clock.now);
        assertThat(jobs.creditDueCashback()).isZero();
    }

    @Test
    void aQueuedChargeWalletLaterRefusesGetsNoCashback() {
        DriverSubscriptionPlan daily = plan(ORG, null, SubscriptionPeriod.DAILY, "100");
        when(sales.book(anyString(), anyString(), anyString(), anyString(), any(), anyString())).thenReturn(SaleJournalUseCase.Outcome.QUEUED);
        subscriptions.subscribe(ORG, DRIVER, daily.id());
        when(sales.book(anyString(), anyString(), anyString(), anyString(), any(), anyString()))
                .thenThrow(new SaleRefusedException("ACCOUNT_FROZEN", "frozen"));
        clock.now = clock.now.plus(Duration.ofDays(1));

        assertThat(jobs.creditDueCashback()).isZero();
        assertThat(subscriptions.history(ORG, DRIVER, new Paging.Query(0, 20)).items().get(0)).satisfies(c -> {
            assertThat(c.status()).isEqualTo(ChargeStatus.FAILED);
            assertThat(c.cashbackStatus()).isEqualTo(CashbackStatus.NONE);
        });
    }

    @Test
    void aCashbackWalletCannotTakeIsTriedAgain() {
        DriverSubscriptionPlan daily = plan(ORG, null, SubscriptionPeriod.DAILY, "100");
        subscriptions.subscribe(ORG, DRIVER, daily.id());
        clock.now = clock.now.plus(Duration.ofDays(1));
        wallet.down = true;

        assertThat(jobs.creditDueCashback()).isZero();
        wallet.down = false;
        assertThat(jobs.creditDueCashback()).isEqualTo(1);
    }

    @Test
    void aRenewalIsChargedOncePerPeriodAndBlockedRenewalsAreTriedAgainOnceDuesAllow() {
        DriverSubscriptionPlan daily = plan(ORG, null, SubscriptionPeriod.DAILY, "100");
        subscriptions.subscribe(ORG, DRIVER, daily.id());
        clock.now = Instant.parse("2026-10-31T18:31:00Z");
        wallet.earnings = BigDecimal.ZERO;
        wallet.dues = new BigDecimal("280");

        assertThat(jobs.renewDue()).isZero();
        assertThat(store.find(ORG, DRIVER).orElseThrow().status()).isEqualTo(SubscriptionStatus.BLOCKED_DUES);
        assertThat(subscriptions.status(ORG, DRIVER).blockedReason()).isEqualTo(BlockedReason.DUES_LIMIT);

        wallet.dues = BigDecimal.ZERO;
        assertThat(jobs.renewDue()).isZero(); // tried again only after the retry wait
        clock.now = clock.now.plus(Duration.ofMinutes(31));
        assertThat(jobs.renewDue()).isEqualTo(1);
        DriverSubscription renewed = store.find(ORG, DRIVER).orElseThrow();
        assertThat(renewed.status()).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(renewed.currentPeriodStart()).isEqualTo(TODAY.plusDays(1));
        assertThat(subscriptions.history(ORG, DRIVER, new Paging.Query(0, 20)).totalElements()).isEqualTo(2);
        verify(sales).book(ORG, "driver-subscription:" + renewed.id() + ":2026-11-01", "BESTRIDE_RIDER_APP", "DRIVER_SUBSCRIPTION",
                WalletPosting.SaleSource.EARNINGS, DRIVER);
    }

    @Test
    void aLateRenewalStartsTodayAndNeverChargesDaysGoneBy() {
        DriverSubscriptionPlan daily = plan(ORG, null, SubscriptionPeriod.DAILY, "100");
        subscriptions.subscribe(ORG, DRIVER, daily.id());
        clock.now = Instant.parse("2026-11-03T05:00:00Z");

        assertThat(jobs.renewDue()).isEqualTo(1);
        assertThat(store.find(ORG, DRIVER).orElseThrow().currentPeriodStart()).isEqualTo(LocalDate.of(2026, 11, 3));
    }

    @Test
    void aRenewalWhosePlanWasSwitchedOffMovesToThePlanOfTheSamePeriodOrExpires() {
        DriverSubscriptionPlan daily = plan(ORG, null, SubscriptionPeriod.DAILY, "100");
        subscriptions.subscribe(ORG, DRIVER, daily.id());
        plans.update(ORG, "admin", daily.id(), new DriverSubscriptionPlanUseCase.Command(null, "old", null, new BigDecimal("100"), null, null,
                false, null, null, 0L));
        DriverSubscriptionPlan newer = plan(ORG, null, SubscriptionPeriod.DAILY, "90");
        clock.now = Instant.parse("2026-10-31T18:31:00Z");

        assertThat(jobs.renewDue()).isEqualTo(1);
        assertThat(store.find(ORG, DRIVER).orElseThrow().planId()).isEqualTo(newer.id());

        plans.update(ORG, "admin", newer.id(), new DriverSubscriptionPlanUseCase.Command(null, "gone", null, new BigDecimal("90"), null, null,
                false, null, null, 0L));
        clock.now = clock.now.plus(Duration.ofDays(1));
        assertThat(jobs.renewDue()).isZero();
        assertThat(store.find(ORG, DRIVER).orElseThrow()).satisfies(s -> {
            assertThat(s.status()).isEqualTo(SubscriptionStatus.EXPIRED);
            assertThat(s.blockedReason()).isEqualTo(BlockedReason.PLAN_UNAVAILABLE);
        });
    }

    @Test
    void aSubscriptionWithoutAutoRenewEndsWithItsPeriodAndIsNotRenewed() {
        DriverSubscriptionPlan daily = plan(ORG, null, SubscriptionPeriod.DAILY, "100");
        subscriptions.subscribe(ORG, DRIVER, daily.id());
        assertThat(subscriptions.setAutoRenew(ORG, DRIVER, false).subscription().autoRenew()).isFalse();
        clock.now = Instant.parse("2026-10-31T18:31:00Z");

        assertThat(jobs.renewDue()).isZero();
        assertThat(subscriptions.status(ORG, DRIVER)).satisfies(s -> {
            assertThat(s.active()).isFalse();
            assertThat(s.blockedReason()).isEqualTo(BlockedReason.EXPIRED);
        });
        assertThatThrownBy(() -> subscriptions.setAutoRenew(ORG, "someone-else", true)).isInstanceOf(FranchiseException.class);
    }

    @Test
    void anAutoRenewingDriverStaysActiveForTheGraceWhileTheRenewalIsDue() {
        DriverSubscriptionPlan daily = plan(ORG, null, SubscriptionPeriod.DAILY, "100");
        subscriptions.subscribe(ORG, DRIVER, daily.id());

        clock.now = Instant.parse("2026-10-31T19:30:00Z"); // an hour past the end
        assertThat(subscriptions.status(ORG, DRIVER).active()).isTrue();
        clock.now = Instant.parse("2026-10-31T21:00:00Z"); // past the two-hour grace
        assertThat(subscriptions.status(ORG, DRIVER).active()).isFalse();
    }

    @Test
    void remindersGoTheDayBeforeAWeeklyPeriodEndsOnceAndNeverForDailyPlans() {
        DriverSubscriptionPlan weekly = plan(ORG, null, SubscriptionPeriod.WEEKLY, "600");
        DriverSubscriptionPlan daily = plan(ORG, null, SubscriptionPeriod.DAILY, "100");
        subscriptions.subscribe(ORG, DRIVER, weekly.id());
        subscriptions.subscribe(ORG, "drv-2", daily.id());

        assertThat(jobs.remindDue()).isZero(); // drv-2's daily period ends tomorrow: marked, not sent
        clock.now = Instant.parse("2026-11-06T05:00:00Z"); // the weekly period ends on 7 November
        assertThat(jobs.remindDue()).isEqualTo(1);
        assertThat(jobs.remindDue()).isZero();
        verify(notifier, times(1)).periodEnding(any(), org.mockito.ArgumentMatchers.argThat(p -> p.id().equals(weekly.id())));
        assertThat(store.find(ORG, DRIVER).orElseThrow().reminderSentFor()).isEqualTo(LocalDate.of(2026, 11, 7));
    }

    @Test
    void aFailingReminderIsTriedAgain() {
        DriverSubscriptionPlan weekly = plan(ORG, null, SubscriptionPeriod.WEEKLY, "600");
        subscriptions.subscribe(ORG, DRIVER, weekly.id());
        clock.now = Instant.parse("2026-11-06T05:00:00Z");
        org.mockito.Mockito.doThrow(new IllegalStateException("queue")).doNothing().when(notifier).periodEnding(any(), any());

        assertThat(jobs.remindDue()).isZero();
        assertThat(jobs.remindDue()).isEqualTo(1);
    }

    @Test
    void aRenewalThatFailsUnexpectedlyIsReleasedForTheNextRun() {
        DriverSubscriptionPlan daily = plan(ORG, null, SubscriptionPeriod.DAILY, "100");
        subscriptions.subscribe(ORG, DRIVER, daily.id());
        clock.now = Instant.parse("2026-10-31T18:31:00Z");
        wallet.down = true;

        assertThat(jobs.renewDue()).isZero();
        wallet.down = false;
        assertThat(jobs.renewDue()).isEqualTo(1);
    }

    // ---- lists and isolation ----------------------------------------------------------------------------------------------------

    @Test
    void adminsSeeOnlyTheirOrganizationsSubscriptionsAndCharges() {
        DriverSubscriptionPlan daily = plan(ORG, null, SubscriptionPeriod.DAILY, "100");
        driverOf("fr-1", "drv-f");
        subscriptions.subscribe(ORG, DRIVER, daily.id());
        subscriptions.subscribe(ORG, "drv-f", daily.id());
        String id = store.find(ORG, DRIVER).orElseThrow().id();

        assertThat(subscriptions.list(ORG, null, null, null, new Paging.Query(0, 20)).totalElements()).isEqualTo(2);
        assertThat(subscriptions.list(ORG, SubscriptionStatus.ACTIVE, "fr-1", null, new Paging.Query(0, 20)).items())
                .extracting(DriverSubscription::driverUserId).containsExactly("drv-f");
        assertThat(subscriptions.list(ORG, null, null, DRIVER, new Paging.Query(0, 20)).items()).hasSize(1);
        assertThat(subscriptions.list(ORG, SubscriptionStatus.BLOCKED_DUES, null, null, new Paging.Query(0, 20)).items()).isEmpty();
        assertThat(subscriptions.list(OTHER_ORG, null, null, null, new Paging.Query(0, 20)).totalElements()).isZero();
        assertThat(subscriptions.charges(ORG, id, new Paging.Query(0, 20)).items()).hasSize(1);
        assertThatThrownBy(() -> subscriptions.charges(OTHER_ORG, id, new Paging.Query(0, 20)))
                .isInstanceOfSatisfying(FranchiseException.class, e -> assertThat(e.kind()).isEqualTo(FranchiseException.Kind.NOT_FOUND));
        assertThat(subscriptions.plansById(ORG, List.of(daily.id()))).containsKey(daily.id());
        assertThat(subscriptions.plansById(OTHER_ORG, List.of(daily.id()))).isEmpty();
        assertThat(subscriptions.plansById(ORG, List.of())).isEmpty();
        assertThat(subscriptions.overview(OTHER_ORG, DRIVER).subscription()).isNull();
        assertThat(subscriptions.history(OTHER_ORG, DRIVER, new Paging.Query(0, 20)).items()).isEmpty();
    }

    @Test
    void anOrganizationWithoutPlansDoesNotRequireASubscription() {
        assertThat(subscriptions.status(ORG, DRIVER)).satisfies(s -> {
            assertThat(s.required()).isFalse();
            assertThat(s.active()).isFalse();
            assertThat(s.validUntil()).isNull();
        });
    }

    /** A Wallet double: the balance it answers, the cashbacks it credited, and whether it is down. */
    private static final class FakeWallet implements DriverWallet {
        BigDecimal earnings = new BigDecimal("1000");
        BigDecimal dues = BigDecimal.ZERO;
        boolean down;
        final List<String> credits = new ArrayList<>();

        @Override
        public Balance balance(String tenantId, String driverUserId) {
            if (down) {
                throw new DownstreamUnavailableException("wallet", DownstreamUnavailableException.Reason.FAILED, null);
            }
            return new Balance(earnings, dues);
        }

        @Override
        public void creditCashback(String tenantId, String appCode, String driverUserId, BigDecimal amount, String currency, String eventId) {
            if (down) {
                throw new DownstreamUnavailableException("wallet", DownstreamUnavailableException.Reason.FAILED, null);
            }
            credits.add(eventId + "=" + amount.toPlainString());
        }
    }

    /** A clock the test moves. */
    private static final class MovingClock extends Clock {
        Instant now;

        MovingClock(Instant now) {
            this.now = now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
