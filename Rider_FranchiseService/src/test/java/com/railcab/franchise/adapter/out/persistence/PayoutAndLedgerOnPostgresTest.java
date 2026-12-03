package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.franchise.application.CommissionLedgerService;
import com.railcab.franchise.application.CommissionLedgerUseCase.PostCommand;
import com.railcab.franchise.application.CommissionPlanService;
import com.railcab.franchise.application.CommissionPlanUseCase;
import com.railcab.franchise.application.LedgerQueryService;
import com.railcab.franchise.application.LedgerQueryUseCase;
import com.railcab.franchise.application.MemberQueryService;
import com.railcab.franchise.application.MemberQueryUseCase;
import com.railcab.franchise.application.PayoutRuleService;
import com.railcab.franchise.application.PayoutRuleUseCase;
import com.railcab.franchise.application.PayoutService;
import com.railcab.franchise.application.PayoutUseCase;
import com.railcab.franchise.application.RuleResolver;
import com.railcab.franchise.domain.CoreSettings;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseException.Kind;
import com.railcab.franchise.domain.FranchiseSettings;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.audit.AuditRecorder;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.CommissionPlan.PlanLine;
import com.railcab.franchise.domain.commission.LedgerEntry;
import com.railcab.franchise.domain.fee.FeeTermsDraft;
import com.railcab.franchise.domain.fee.FeeValueType;
import com.railcab.franchise.domain.fee.GstTreatment;
import com.railcab.franchise.domain.fee.PercentageBase;
import com.railcab.franchise.domain.payout.PayoutDisburser;
import com.railcab.franchise.domain.earnings.EarningsOwnerType;
import com.railcab.franchise.domain.earnings.WalletEarnings;
import com.railcab.franchise.domain.payout.PayoutRequest;
import com.railcab.franchise.domain.payout.PayoutRequestStore;
import com.railcab.franchise.domain.payout.PayoutStatus;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.support.PostgresTestDatabase;
import com.railcab.franchise.support.TestSettings;

/**
 * Payout requests, the ledger reads and the member list on a real PostgreSQL: balance and minimum checks, the fee, the state machine,
 * self-approval, concurrency, organization isolation, statement totals with GST, and place counts.
 */
class PayoutAndLedgerOnPostgresTest {
    private static final String A = "org-a";
    private static final String B = "org-b";
    private static final String OWNER = "owner-1";
    private static final String ADMIN = "admin-1";
    private static final LocalDate DAY = LocalDate.parse("2026-10-31");

    private PostgresTestDatabase db;
    private Clock clock;
    private AuditRecorder audit;
    private PayoutDisburser disburser;
    private WalletEarnings wallet;
    private JdbcFranchiseStore franchises;
    private JdbcLedgerStore ledger;
    private JdbcPayoutRequestStore requestStore;
    private RuleResolver resolver;
    private CommissionLedgerService ledgerService;
    private PayoutService payouts;
    private PayoutRuleService payoutRules;
    private LedgerQueryService ledgerQuery;

    @BeforeEach
    void setUp() {
        db = PostgresTestDatabase.fresh();
        clock = PostgresTestDatabase.CLOCK;
        audit = mock(AuditRecorder.class);
        disburser = mock(PayoutDisburser.class);
        wallet = mock(WalletEarnings.class);
        franchises = new JdbcFranchiseStore(db.jdbc(), clock);
        ledger = new JdbcLedgerStore(db.jdbc());
        requestStore = new JdbcPayoutRequestStore(db.jdbc(), clock);
        var planStore = new JdbcCommissionPlanStore(db.jdbc(), db.transaction(), clock);
        var ruleStore = new JdbcPayoutRuleStore(db.jdbc(), db.transaction(), clock);
        resolver = new RuleResolver(new JdbcFeeScheduleStore(db.jdbc(), db.transaction(), clock), planStore,
                new JdbcReferralPlanStore(db.jdbc(), db.transaction(), clock), ruleStore);
        ledgerService = new CommissionLedgerService(resolver, ledger, franchises, db.transaction(), clock, TestSettings.core());
        payouts = payoutService(TestSettings.core());
        ledgerQuery = new LedgerQueryService(ledger);
        var settings = new FranchiseSettings("RBM", 5, "FRANCHISE_OWNER", "FRANCHISE_AGENT", "INR");
        payoutRules = new PayoutRuleService(ruleStore, franchises, TestSettings.core(), settings, audit, clock);
        franchises.insert(A, "f1", "RBM-00001", OWNER);
        franchises.insert(B, "f2", "RBM-00001", "owner-2");
        new CommissionPlanService(planStore, franchises, TestSettings.core(), audit, clock).create(A, ADMIN, new CommissionPlanUseCase.Command(RuleScope.ofVertical("RIDE"),
                LocalDate.parse("2026-01-01"), null, GstTreatment.INCLUSIVE, null, null, null, null, null, null, null,
                List.of(new PlanLine(CommissionParty.PLATFORM, 6000), new PlanLine(CommissionParty.OWNER, 4000)), null));
        new CommissionPlanService(planStore, franchises, TestSettings.core(), audit, clock).create(B, ADMIN, new CommissionPlanUseCase.Command(RuleScope.ofVertical("RIDE"),
                LocalDate.parse("2026-01-01"), null, GstTreatment.NOT_APPLICABLE, null, null, null, null, null, null, null,
                List.of(new PlanLine(CommissionParty.OWNER, 10000)), null));
    }

    private PayoutService payoutService(CoreSettings core) {
        return new PayoutService(requestStore, wallet, franchises, resolver, disburser, core, audit, clock);
    }

    /** Posts two subscriptions of 1000, which book 338.98 each to the owner (677.96 in all) and 152.54 each to the tax party. */
    private void postTwoSubscriptions() {
        for (String event : List.of("evt-1", "evt-2")) {
            ledgerService.post(new PostCommand(A, "f1", event, "DRIVER_DAILY_SUBSCRIPTION", "RIDE", new BigDecimal("1000"), "INR", DAY,
                    Map.of(CommissionParty.OWNER, OWNER), 0));
        }
    }

    private void minimumAndFeeRule() {
        payoutRules.create(A, ADMIN, new PayoutRuleUseCase.Command(RuleScope.platform(), new BigDecimal("100"),
                new FeeTermsDraft(FeeValueType.PERCENTAGE, null, 200, PercentageBase.PAYOUT_AMOUNT, null, null, GstTreatment.EXCLUSIVE, null), null,
                LocalDate.parse("2026-01-01"), null, null));
    }

    private int requestCount;

    /** An older Franchise payout request of the owner (shadow mode), as they were stored before payouts moved to the wallet. */
    private PayoutRequest requested(String amount) {
        BigDecimal value = new BigDecimal(amount).setScale(2);
        BigDecimal zero = new BigDecimal("0.00");
        return requestStore.insert(new PayoutRequest("pr-" + (++requestCount), A, "f1", CommissionParty.OWNER, OWNER, value, "INR", zero, zero, zero,
                value, PayoutStatus.REQUESTED, OWNER, null, null, null, null, null, null, null, clock.instant(), 0));
    }

    private static void assertKind(Runnable action, Kind kind) {
        assertThatThrownBy(action::run).isInstanceOf(FranchiseException.class).satisfies(e -> assertThat(((FranchiseException) e).kind()).isEqualTo(kind));
    }

    // ---- requesting (forwarded to the wallet, the only ledger of money) ----

    private static final String TOKEN = "Bearer owner-token";

    /** The wallet's answer to a payout it accepted. */
    private static WalletEarnings.Payout walletPayout(EarningsOwnerType type, String ownerId, String amount, boolean replayed) {
        return new WalletEarnings.Payout("wp-1", type, ownerId, "RIDE", new BigDecimal(amount), "INR", "PENDING_APPROVAL", null, null, null,
                "2026-10-31T10:00:00Z", replayed);
    }

    private void walletAccepts() {
        when(wallet.requestPayout(any(), any(), any(), any(), any(), any())).thenAnswer(call -> walletPayout(call.getArgument(1), call.getArgument(2),
                ((WalletEarnings.PayoutAsk) call.getArgument(5)).amount().toPlainString(), false));
    }

    /** The franchise f1 takes RIDE, so a payout without an application is paid from RIDE's clearing account. */
    private void takesRide() {
        franchises.addApplication(A, "f1", "RIDE", 5, new BigDecimal("0"), "INR", null);
    }

    private WalletEarnings.Payout ask(String caller, PayoutUseCase.RequestCommand command) {
        return payouts.request(A, caller, TOKEN, "key-1", command);
    }

    @Test
    void anOwnersPayoutIsAskedOfTheWalletFromTheFranchisesEarningsWithTheirTokenAndKeyAndAudited() {
        takesRide();
        walletAccepts();

        WalletEarnings.Payout payout = ask(OWNER, new PayoutUseCase.RequestCommand("f1", CommissionParty.OWNER, new BigDecimal("500"), "INR", null, "  monthly "));

        assertThat(payout.ownerType()).isEqualTo(EarningsOwnerType.FRANCHISE);
        verify(wallet).requestPayout(org.mockito.ArgumentMatchers.eq(A), org.mockito.ArgumentMatchers.eq(EarningsOwnerType.FRANCHISE),
                org.mockito.ArgumentMatchers.eq("f1"), org.mockito.ArgumentMatchers.eq(TOKEN), org.mockito.ArgumentMatchers.eq("key-1"),
                argThat(a -> a.appCode().equals("RIDE") && a.amount().compareTo(new BigDecimal("500.00")) == 0 && a.currency().equals("INR")
                        && a.note().equals("monthly")));
        verify(audit).record(argThat(c -> c.action().equals("PAYOUT_REQUESTED") && c.actorUserId().equals(OWNER) && c.subjectId().equals("wp-1")));
        assertThat(requestStore.list(A, new PayoutRequestStore.Filter(null, null, null), new Paging.Query(0, 10)).items())
                .as("Franchise keeps no payout row and no balance of its own").isEmpty();
    }

    @Test
    void aRepeatedAskIsTheSamePayoutAndIsNotAuditedTwice() {
        takesRide();
        when(wallet.requestPayout(any(), any(), any(), any(), any(), any())).thenReturn(walletPayout(EarningsOwnerType.FRANCHISE, "f1", "10", true));

        assertThat(ask(OWNER, new PayoutUseCase.RequestCommand("f1", CommissionParty.OWNER, new BigDecimal("10"), "INR")).replayed()).isTrue();

        verify(audit, never()).record(argThat(c -> c.action().equals("PAYOUT_REQUESTED")));
    }

    @Test
    void whenTheCallerSendsNoKeyOneIsMadeSoTheWalletCanStillRecogniseARetry() {
        takesRide();
        walletAccepts();

        payouts.request(A, OWNER, TOKEN, " ", new PayoutUseCase.RequestCommand("f1", CommissionParty.OWNER, new BigDecimal("10"), "INR"));

        verify(wallet).requestPayout(any(), any(), any(), any(), argThat(k -> k.startsWith("franchise-payout:")), any());
    }

    @Test
    void theWalletsRefusalIsTheAnswerAndNothingIsAudited() {
        takesRide();
        when(wallet.requestPayout(any(), any(), any(), any(), any(), any()))
                .thenThrow(FranchiseException.conflict("INSUFFICIENT_BALANCE: above the available balance"));

        assertKind(() -> ask(OWNER, new PayoutUseCase.RequestCommand("f1", CommissionParty.OWNER, new BigDecimal("10"), "INR")), Kind.CONFLICT);
        verify(audit, never()).record(argThat(c -> c.action().equals("PAYOUT_REQUESTED")));
    }

    @Test
    void theWalletBeingDownIsA503AndNeverASuccess() {
        takesRide();
        when(wallet.requestPayout(any(), any(), any(), any(), any(), any()))
                .thenThrow(new com.railcab.resilient.DownstreamUnavailableException("wallet-service",
                        com.railcab.resilient.DownstreamUnavailableException.Reason.FAILED, new RuntimeException("down")));

        assertThatThrownBy(() -> ask(OWNER, new PayoutUseCase.RequestCommand("f1", CommissionParty.OWNER, new BigDecimal("10"), "INR")))
                .isInstanceOf(com.railcab.resilient.DownstreamUnavailableException.class);
        verify(audit, never()).record(argThat(c -> c.action().equals("PAYOUT_REQUESTED")));
    }

    @Test
    void thePayoutRuleMinimumIsCheckedInFranchiseBeforeTheWalletIsAsked() {
        takesRide();
        walletAccepts();
        minimumAndFeeRule();

        assertKind(() -> ask(OWNER, new PayoutUseCase.RequestCommand("f1", CommissionParty.OWNER, new BigDecimal("99.99"), "INR")), Kind.INVALID);
        verify(wallet, never()).requestPayout(any(), any(), any(), any(), any(), any());

        // The wallet pays the amount asked: the rule's fee is not taken from a wallet payout.
        ask(OWNER, new PayoutUseCase.RequestCommand("f1", CommissionParty.OWNER, new BigDecimal("200"), "INR"));
        verify(wallet).requestPayout(any(), any(), any(), any(), any(), argThat(a -> a.amount().compareTo(new BigDecimal("200.00")) == 0));
    }

    @Test
    void aRuleInAnotherCurrencyDoesNotApply() {
        takesRide();
        walletAccepts();
        payoutRules.create(A, ADMIN, new PayoutRuleUseCase.Command(RuleScope.platform(), new BigDecimal("1000"), null, "USD", LocalDate.parse("2026-01-01"), null, null));

        assertThat(ask(OWNER, new PayoutUseCase.RequestCommand("f1", CommissionParty.OWNER, new BigDecimal("10"), "INR")).payoutId()).isEqualTo("wp-1");
    }

    @Test
    void theApplicationIsTheFranchisesOwnAndIsRequiredWhenItTakesSeveral() {
        takesRide();
        walletAccepts();
        assertKind(() -> ask(OWNER, new PayoutUseCase.RequestCommand("f1", CommissionParty.OWNER, new BigDecimal("10"), "INR", "FOOD", null)), Kind.INVALID);
        franchises.addApplication(A, "f1", "MATRIMONY", 5, new BigDecimal("0"), "INR", null);
        assertKind(() -> ask(OWNER, new PayoutUseCase.RequestCommand("f1", CommissionParty.OWNER, new BigDecimal("10"), "INR")), Kind.INVALID);

        ask(OWNER, new PayoutUseCase.RequestCommand("f1", CommissionParty.OWNER, new BigDecimal("10"), "INR", "matrimony", null));

        verify(wallet).requestPayout(any(), any(), any(), any(), any(), argThat(a -> a.appCode().equals("MATRIMONY")));
    }

    @Test
    void badRequestsAreRefusedWithTheRightKindAndNeverReachTheWallet() {
        takesRide();
        PayoutUseCase.RequestCommand ten = new PayoutUseCase.RequestCommand("f1", CommissionParty.OWNER, new BigDecimal("10"), "INR");

        assertKind(() -> payouts.request(A, null, TOKEN, "k", ten), Kind.INVALID);
        assertKind(() -> payouts.request(A, " ", TOKEN, "k", ten), Kind.INVALID);
        assertKind(() -> payouts.request(A, OWNER, null, "k", ten), Kind.INVALID);
        for (CommissionParty party : List.of(CommissionParty.PLATFORM, CommissionParty.REFERRER, CommissionParty.MEMBER_CASHBACK)) {
            // A referrer's or member's cashback share is credited to their own wallet; it is not paid out here.
            assertKind(() -> ask(OWNER, new PayoutUseCase.RequestCommand("f1", party, new BigDecimal("10"), "INR")), Kind.INVALID);
        }
        assertKind(() -> ask(OWNER, new PayoutUseCase.RequestCommand("f1", null, new BigDecimal("10"), "INR")), Kind.INVALID);
        assertKind(() -> ask(OWNER, new PayoutUseCase.RequestCommand("f1", CommissionParty.OWNER, BigDecimal.ZERO, "INR")), Kind.INVALID);
        assertKind(() -> ask(OWNER, new PayoutUseCase.RequestCommand("f1", CommissionParty.OWNER, null, "INR")), Kind.INVALID);
        assertKind(() -> ask(OWNER, new PayoutUseCase.RequestCommand("f1", CommissionParty.OWNER, new BigDecimal("0.001"), "INR")), Kind.INVALID);
        assertKind(() -> ask(OWNER, new PayoutUseCase.RequestCommand("f1", CommissionParty.OWNER, new BigDecimal("10"), null)), Kind.INVALID);
        assertKind(() -> ask(OWNER, new PayoutUseCase.RequestCommand("f1", CommissionParty.OWNER, new BigDecimal("10"), "ZZZ9")), Kind.INVALID);
        assertKind(() -> ask(OWNER, new PayoutUseCase.RequestCommand("nope", CommissionParty.OWNER, new BigDecimal("10"), "INR")), Kind.NOT_FOUND);
        verify(wallet, never()).requestPayout(any(), any(), any(), any(), any(), any());
    }

    @Test
    void anotherOrganizationsFranchiseIsNotFound() {
        takesRide();

        assertKind(() -> payouts.request(B, OWNER, TOKEN, "k", new PayoutUseCase.RequestCommand("f1", CommissionParty.OWNER, new BigDecimal("10"), "INR")),
                Kind.NOT_FOUND);
        verify(wallet, never()).requestPayout(any(), any(), any(), any(), any(), any());
    }

    @Test
    void aPersonCannotAskForAShareThatIsNotTheirs() {
        takesRide();

        // Someone who is not the owner is told the franchise is not there (nothing about it or its money is revealed).
        assertKind(() -> ask("owner-9", new PayoutUseCase.RequestCommand("f1", CommissionParty.OWNER, new BigDecimal("1"), "INR")), Kind.NOT_FOUND);
        // The owner has never been placed as an agent, so the agent share is not theirs to ask for either.
        assertKind(() -> ask(OWNER, new PayoutUseCase.RequestCommand("f1", CommissionParty.AGENT, new BigDecimal("1"), "INR")), Kind.FORBIDDEN);
        verify(wallet, never()).requestPayout(any(), any(), any(), any(), any(), any());
    }

    @Test
    void aStrangerGetsNoAnswerAboutAFranchiseNotEvenItsPayoutRule() {
        takesRide();
        minimumAndFeeRule();

        // An amount below the platform minimum of 100 would have shown the rule ("The smallest payout is 100.00 INR") before.
        for (CommissionParty party : List.of(CommissionParty.OWNER, CommissionParty.AGENT)) {
            Throwable refused = org.assertj.core.api.Assertions.catchThrowable(
                    () -> ask("stranger", new PayoutUseCase.RequestCommand("f1", party, new BigDecimal("1"), "INR")));
            assertThat(refused).isInstanceOf(FranchiseException.class);
            assertThat(((FranchiseException) refused).kind()).isEqualTo(Kind.NOT_FOUND);
            assertThat(refused.getMessage()).doesNotContain("smallest").doesNotContain("100");
        }
    }

    /** The franchise f1 takes RIDE (5 places) and the person is placed in it as an agent. */
    private void placeAgent(String userId) {
        takesRide();
        franchises.recordAgent(A, "f1", userId, "RIDE", null, "Sita", "sita@x.co", null);
    }

    @Test
    void anAgentPlacedInTheFranchiseIsPaidFromTheirOwnAgentEarnings() {
        placeAgent("agent-1");
        walletAccepts();

        WalletEarnings.Payout payout = ask("agent-1", new PayoutUseCase.RequestCommand("f1", CommissionParty.AGENT, new BigDecimal("5"), "INR"));

        assertThat(payout.ownerType()).isEqualTo(EarningsOwnerType.AGENT);
        assertThat(payout.ownerId()).isEqualTo("agent-1");
        // Being an agent does not make the owner's share theirs.
        assertKind(() -> ask("agent-1", new PayoutUseCase.RequestCommand("f1", CommissionParty.OWNER, new BigDecimal("5"), "INR")), Kind.FORBIDDEN);
    }

    @Test
    void anAgentOfAClosedFranchiseKeepsTheRightToBePaidWhatTheyEarned() {
        placeAgent("agent-1");
        walletAccepts();
        db.jdbc().getJdbcTemplate().update("update franchise set status = 'CLOSED' where id = 'f1'");

        assertThat(ask("agent-1", new PayoutUseCase.RequestCommand("f1", CommissionParty.AGENT, new BigDecimal("5"), "INR")).ownerId()).isEqualTo("agent-1");
    }

    // ---- deciding ----

    @Test
    void anAdministratorApprovesAndRepeatingTheSameDecisionIsHarmless() {
        postTwoSubscriptions();
        PayoutRequest request = requested("100");

        PayoutRequest approved = payouts.decide(A, ADMIN, request.id(), PayoutUseCase.Decision.APPROVE, "  ok  ");
        PayoutRequest again = payouts.decide(A, ADMIN, request.id(), PayoutUseCase.Decision.APPROVE, null);

        assertThat(approved.status()).isEqualTo(PayoutStatus.APPROVED);
        assertThat(approved.approvedBy()).isEqualTo(ADMIN);
        assertThat(approved.decisionNote()).isEqualTo("ok");
        assertThat(approved.decidedAt()).isEqualTo(PostgresTestDatabase.NOW);
        assertThat(approved.version()).isEqualTo(1);
        assertThat(again).isEqualTo(approved);
        verify(audit, times(1)).record(argThat(c -> c.action().equals("PAYOUT_APPROVED") && c.actorUserId().equals(ADMIN)));
        verify(disburser, never()).disburse(any());
    }

    @Test
    void theOppositeDecisionOnADecidedRequestIsAConflictAndNobodyDecidesTheirOwnRequest() {
        postTwoSubscriptions();
        PayoutRequest request = requested("100");

        assertKind(() -> payouts.decide(A, OWNER, request.id(), PayoutUseCase.Decision.APPROVE, null), Kind.FORBIDDEN);
        payouts.decide(A, ADMIN, request.id(), PayoutUseCase.Decision.REJECT, "no funds");
        assertKind(() -> payouts.decide(A, "admin-2", request.id(), PayoutUseCase.Decision.APPROVE, null), Kind.CONFLICT);
        assertThat(payouts.decide(A, "admin-2", request.id(), PayoutUseCase.Decision.REJECT, null).approvedBy()).isEqualTo(ADMIN);
        assertThat(requestStore.find(A, request.id())).get().extracting(PayoutRequest::status).isEqualTo(PayoutStatus.REJECTED);
    }

    @Test
    void aRequestedByAnotherUserForTheSamePersonCannotBeDecidedByThatPersonEither() {
        PayoutRequest forOwner = requestStore.insert(new PayoutRequest("px", A, "f1", CommissionParty.OWNER, OWNER, new BigDecimal("10.00"), "INR",
                new BigDecimal("0.00"), new BigDecimal("0.00"), new BigDecimal("0.00"), new BigDecimal("10.00"), PayoutStatus.REQUESTED, "clerk-1", null, null, null, null,
                null, null, null, clock.instant(), 0));

        assertKind(() -> payouts.decide(A, "clerk-1", forOwner.id(), PayoutUseCase.Decision.APPROVE, null), Kind.FORBIDDEN);
        assertKind(() -> payouts.decide(A, OWNER, forOwner.id(), PayoutUseCase.Decision.APPROVE, null), Kind.FORBIDDEN);
        assertThat(payouts.decide(A, ADMIN, forOwner.id(), PayoutUseCase.Decision.APPROVE, null).status()).isEqualTo(PayoutStatus.APPROVED);
    }

    @Test
    void decidingNeedsAKnownRequestOfTheSameOrganizationAndADecision() {
        postTwoSubscriptions();
        PayoutRequest request = requested("100");

        assertKind(() -> payouts.decide(A, ADMIN, "missing", PayoutUseCase.Decision.APPROVE, null), Kind.NOT_FOUND);
        assertKind(() -> payouts.decide(B, ADMIN, request.id(), PayoutUseCase.Decision.APPROVE, null), Kind.NOT_FOUND);
        assertKind(() -> payouts.decide(A, null, request.id(), PayoutUseCase.Decision.APPROVE, null), Kind.INVALID);
        assertKind(() -> payouts.decide(A, ADMIN, request.id(), null, null), Kind.INVALID);
        assertThat(requestStore.find(A, request.id())).get().extracting(PayoutRequest::status).isEqualTo(PayoutStatus.REQUESTED);
    }

    @Test
    void anApprovalAndARejectionAtTheSameTimeLeaveExactlyOneDecision() throws Exception {
        postTwoSubscriptions();
        PayoutRequest request = requested("100");
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Object> approve = pool.submit(() -> attempt(request.id(), "admin-a", PayoutUseCase.Decision.APPROVE));
            Future<Object> reject = pool.submit(() -> attempt(request.id(), "admin-b", PayoutUseCase.Decision.REJECT));
            List<Object> results = List.of(approve.get(), reject.get());

            assertThat(results).filteredOn(PayoutRequest.class::isInstance).hasSize(1);
            assertThat(results).filteredOn(FranchiseException.class::isInstance).singleElement()
                    .satisfies(e -> assertThat(((FranchiseException) e).kind()).isEqualTo(Kind.CONFLICT));
            PayoutRequest finalState = requestStore.find(A, request.id()).orElseThrow();
            assertThat(finalState.status()).isNotEqualTo(PayoutStatus.REQUESTED);
            assertThat(finalState.version()).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    private Object attempt(String id, String decider, PayoutUseCase.Decision decision) {
        try {
            return payouts.decide(A, decider, id, decision, null);
        } catch (FranchiseException e) {
            return e;
        }
    }

    @Test
    void theDisburserIsCalledOnlyWhenTheSettingTurnsDisbursementOnAndOnlyForApprovals() {
        postTwoSubscriptions();
        when(disburser.disburse(any())).thenReturn(PayoutDisburser.Outcome.NOT_ENABLED);
        PayoutService enabled = payoutService(TestSettings.coreWithDisbursement());
        PayoutRequest toApprove = requested("100");
        PayoutRequest toReject = requested("100");

        enabled.decide(A, ADMIN, toReject.id(), PayoutUseCase.Decision.REJECT, null);
        verify(disburser, never()).disburse(any());
        enabled.decide(A, ADMIN, toApprove.id(), PayoutUseCase.Decision.APPROVE, null);

        verify(disburser, times(1)).disburse(argThat(r -> r.id().equals(toApprove.id()) && r.status() == PayoutStatus.APPROVED));
    }

    // ---- listing and isolation ----

    @Test
    void requestsAreListedNewestFirstWithFiltersAndNeverAcrossOrganizations() {
        postTwoSubscriptions();
        PayoutRequest one = requested("100");
        PayoutRequest two = requested("100");
        payouts.decide(A, ADMIN, one.id(), PayoutUseCase.Decision.APPROVE, null);

        assertThat(payouts.list(A, new PayoutRequestStore.Filter(null, null, null), new Paging.Query(0, 10)).items()).extracting(PayoutRequest::id)
                .containsExactlyInAnyOrder(one.id(), two.id());
        assertThat(payouts.list(A, new PayoutRequestStore.Filter(PayoutStatus.APPROVED, null, null), new Paging.Query(0, 10)).items()).extracting(PayoutRequest::id)
                .containsExactly(one.id());
        assertThat(payouts.list(A, new PayoutRequestStore.Filter(null, "f1", OWNER), new Paging.Query(0, 1))).satisfies(page -> {
            assertThat(page.items()).hasSize(1);
            assertThat(page.totalElements()).isEqualTo(2);
        });
        assertThat(payouts.list(A, new PayoutRequestStore.Filter(null, "f9", null), new Paging.Query(0, 10)).items()).isEmpty();
        assertThat(payouts.list(A, new PayoutRequestStore.Filter(null, null, "someone-else"), new Paging.Query(0, 10)).items()).isEmpty();
        assertThat(payouts.list(B, new PayoutRequestStore.Filter(null, null, null), new Paging.Query(0, 10)).items()).isEmpty();
        assertThat(requestStore.find(B, one.id())).isEmpty();
    }

    // ---- ledger reads ----

    @Test
    void entriesAreFilteredAndPagedAndTheGstIsBookedApartUnderTax() {
        postTwoSubscriptions();
        ledgerService.post(new PostCommand(A, "f1", "evt-3", "MARRIAGE_CONFIRMED", "RIDE", new BigDecimal("500"), "INR", LocalDate.parse("2026-11-02"),
                Map.of(CommissionParty.OWNER, OWNER), 0));

        var all = ledgerQuery.entries(A, new LedgerQueryUseCase.Query(null, null, null, null, null, null), new Paging.Query(0, 50));
        assertThat(all.totalElements()).isEqualTo(9);
        assertThat(all.items()).extracting(LedgerEntry::party).contains(CommissionParty.TAX);
        assertThat(ledgerQuery.entries(A, new LedgerQueryUseCase.Query("f1", CommissionParty.OWNER, null, null, null, null), new Paging.Query(0, 50)).totalElements())
                .isEqualTo(3);
        assertThat(ledgerQuery.entries(A, new LedgerQueryUseCase.Query(null, null, OWNER, "MARRIAGE_CONFIRMED", null, null), new Paging.Query(0, 50)).items())
                .extracting(LedgerEntry::eventId).containsOnly("evt-3");
        assertThat(ledgerQuery.entries(A, new LedgerQueryUseCase.Query(null, null, null, null, DAY, DAY), new Paging.Query(0, 50)).totalElements()).isEqualTo(9);
        assertThat(ledgerQuery.entries(A, new LedgerQueryUseCase.Query(null, null, null, null, DAY.plusDays(1), null), new Paging.Query(0, 50)).totalElements()).isZero();
        assertThat(ledgerQuery.entries(A, new LedgerQueryUseCase.Query(null, null, null, null, null, DAY.minusDays(1)), new Paging.Query(0, 50)).totalElements()).isZero();
        assertThat(ledgerQuery.entries(A, new LedgerQueryUseCase.Query(null, null, null, null, null, null), new Paging.Query(1, 4)).items()).hasSize(4);
        assertThat(ledgerQuery.entries(A, new LedgerQueryUseCase.Query(null, null, OWNER, null, null, null).forPerson("owner-9"), new Paging.Query(0, 50)).items()).isEmpty();
        assertThatThrownBy(() -> ledgerQuery.statement(A, new LedgerQueryUseCase.Query(null, null, null, null, DAY, DAY.minusDays(1)))).isInstanceOf(FranchiseException.class);
    }

    @Test
    void theStatementTotalsEachPartyAndShowsNetGstAndGrossWithReversalsIncluded() {
        postTwoSubscriptions();

        var statement = ledgerQuery.statement(A, new LedgerQueryUseCase.Query("f1", null, null, null, DAY, DAY));

        assertThat(statement.franchiseId()).isEqualTo("f1");
        assertThat(statement.lines()).extracting(LedgerQueryUseCase.StatementLine::party).containsExactly(CommissionParty.OWNER, CommissionParty.PLATFORM, CommissionParty.TAX);
        var owner = statement.lines().stream().filter(l -> l.party() == CommissionParty.OWNER).findFirst().orElseThrow();
        assertThat(owner.amount()).isEqualByComparingTo("677.96");
        assertThat(owner.entries()).isEqualTo(2);
        assertThat(statement.summaries()).singleElement().satisfies(s -> {
            assertThat(s.currency()).isEqualTo("INR");
            assertThat(s.net()).isEqualByComparingTo("1694.92");
            assertThat(s.gst()).isEqualByComparingTo("305.08");
            assertThat(s.gross()).isEqualByComparingTo("2000.00");
        });

        ledgerService.reverse(A, "evt-1");
        var after = ledgerQuery.statement(A, new LedgerQueryUseCase.Query("f1", null, null, null, null, null));
        assertThat(after.summaries()).singleElement().satisfies(s -> {
            assertThat(s.net()).isEqualByComparingTo("847.46");
            assertThat(s.gst()).isEqualByComparingTo("152.54");
            assertThat(s.gross()).isEqualByComparingTo("1000.00");
        });
    }

    @Test
    void aPersonSeesOnlyTheirOwnEntriesAndOrganizationsAreKeptApart() {
        postTwoSubscriptions();
        ledgerService.post(new PostCommand(B, "f2", "evt-b", "DRIVER_DAILY_SUBSCRIPTION", "RIDE", new BigDecimal("100"), "INR", DAY,
                Map.of(CommissionParty.OWNER, "owner-2"), 0));

        var mine = ledgerQuery.statement(A, new LedgerQueryUseCase.Query(null, null, null, null, null, null).forPerson(OWNER));
        assertThat(mine.lines()).extracting(LedgerQueryUseCase.StatementLine::party).containsExactly(CommissionParty.OWNER);
        assertThat(ledgerQuery.entries(A, new LedgerQueryUseCase.Query("f2", null, null, null, null, null), new Paging.Query(0, 10)).items()).isEmpty();
        assertThat(ledgerQuery.entries(B, new LedgerQueryUseCase.Query(null, null, null, null, null, null), new Paging.Query(0, 10)).items())
                .extracting(LedgerEntry::eventId).containsOnly("evt-b");
        assertThat(ledgerQuery.statement("org-c", new LedgerQueryUseCase.Query(null, null, null, null, null, null)).summaries()).isEmpty();
        assertThat(ledger.balance(B, "f1", CommissionParty.OWNER, OWNER, "INR")).isEqualByComparingTo("0");
    }

    // ---- members ----

    @Test
    void membersAreListedWithThePlacesUsedOfThePlacesAllowedAndOnlyForTheOwner() {
        franchises.addApplication(A, "f1", "MATRIMONY", 20, new BigDecimal("1000"), "INR");
        franchises.addApplication(A, "f1", "RIDE", 5, new BigDecimal("1000"), "INR");
        franchises.recordAgent(A, "f1", "agent-1", "MATRIMONY", null, "Asha", "asha@example.com", null);
        franchises.recordAgent(A, "f1", "agent-2", "MATRIMONY", null, "Bala", "bala@example.com", "9999999999");
        franchises.recordAgent(A, "f1", "driver-1", "RIDE", null, "Chitra", "chitra@example.com", null);
        var members = new MemberQueryService(franchises);

        MemberQueryUseCase.MemberList list = members.members(A, OWNER, "f1", null, new Paging.Query(0, 2));

        assertThat(list.totalAgentLimit()).isEqualTo(25);
        assertThat(list.totalAgentCount()).isEqualTo(3);
        assertThat(list.applications()).extracting(a -> a.applicationCode() + ":" + a.agentCount() + "/" + a.agentLimit()).containsExactly("MATRIMONY:2/20", "RIDE:1/5");
        assertThat(list.members().totalElements()).isEqualTo(3);
        assertThat(list.members().items()).extracting(m -> m.fullName()).containsExactly("Asha", "Bala");
        assertThat(members.members(A, OWNER, "f1", "ride", new Paging.Query(0, 10)).members().items()).singleElement()
                .satisfies(m -> {
                    assertThat(m.fullName()).isEqualTo("Chitra");
                    assertThat(m.memberType()).isEqualTo("AGENT");
                    assertThat(m.status()).isEqualTo("ACTIVE");
                    assertThat(m.onboardedAt()).isEqualTo(PostgresTestDatabase.NOW);
                });
        assertKind(() -> members.members(A, "someone-else", "f1", null, new Paging.Query(0, 10)), Kind.NOT_FOUND);
        assertKind(() -> members.members(A, null, "f1", null, new Paging.Query(0, 10)), Kind.NOT_FOUND);
        assertKind(() -> members.members(B, "owner-2", "f1", null, new Paging.Query(0, 10)), Kind.NOT_FOUND);
        assertKind(() -> members.members(A, OWNER, "missing", null, new Paging.Query(0, 10)), Kind.NOT_FOUND);
    }
}
