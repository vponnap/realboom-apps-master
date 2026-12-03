package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.franchise.application.CommissionLedgerService;
import com.railcab.franchise.application.CommissionLedgerUseCase.PostCommand;
import com.railcab.franchise.application.CommissionPlanService;
import com.railcab.franchise.application.CommissionPlanUseCase;
import com.railcab.franchise.application.FeeScheduleService;
import com.railcab.franchise.application.FeeScheduleUseCase;
import com.railcab.franchise.application.PayoutRuleService;
import com.railcab.franchise.application.PayoutRuleUseCase;
import com.railcab.franchise.application.ReferralPlanService;
import com.railcab.franchise.application.ReferralPlanUseCase;
import com.railcab.franchise.application.RuleResolveService;
import com.railcab.franchise.application.RuleResolveUseCase;
import com.railcab.franchise.application.RuleResolver;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseException.Kind;
import com.railcab.franchise.domain.FranchiseSettings;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.audit.AuditRecorder;
import com.railcab.franchise.domain.commission.CashbackCondition;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.CommissionPlan;
import com.railcab.franchise.domain.commission.CommissionPlan.PlanLine;
import com.railcab.franchise.domain.commission.CommissionPlanStore;
import com.railcab.franchise.domain.commission.LedgerEntry;
import com.railcab.franchise.domain.commission.ReferralRate;
import com.railcab.franchise.domain.fee.FeeSchedule;
import com.railcab.franchise.domain.fee.FeeTermsDraft;
import com.railcab.franchise.domain.fee.FeeValueType;
import com.railcab.franchise.domain.fee.GstTreatment;
import com.railcab.franchise.domain.fee.PercentageBase;
import com.railcab.franchise.domain.payout.PayoutRule;
import com.railcab.franchise.domain.referral.ReferralPlan;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.domain.rule.ScopeFilter;
import com.railcab.franchise.domain.rule.ScopeLevel;
import com.railcab.franchise.support.PostgresTestDatabase;
import com.railcab.franchise.support.TestSettings;

/**
 * The money rules end to end on a real PostgreSQL: fee schedule, commission plans, referral plans and payout rules with their
 * effective dating, overlap refusal, optimistic locking, edit policy, scope precedence, organization isolation, audit calls, and
 * the version a posted ledger entry keeps.
 */
class MoneyRulesOnPostgresTest {
    private static final String A = "org-a";
    private static final String B = "org-b";
    private static final String ADMIN = "admin-1";
    /** The day the tests run at (PostgresTestDatabase.NOW is 2026-10-31). */
    private static final LocalDate TODAY = LocalDate.parse("2026-10-31");

    private PostgresTestDatabase db;
    private AuditRecorder audit;
    private JdbcFranchiseStore franchiseStore;
    private JdbcFeeScheduleStore feeStore;
    private JdbcCommissionPlanStore planStore;
    private JdbcReferralPlanStore referralStore;
    private JdbcPayoutRuleStore payoutRuleStore;
    private JdbcLedgerStore ledgerStore;
    private FeeScheduleService fees;
    private CommissionPlanService plans;
    private ReferralPlanService referrals;
    private PayoutRuleService payoutRules;
    private RuleResolver resolver;
    private RuleResolveService resolve;

    @BeforeEach
    void setUp() {
        db = PostgresTestDatabase.fresh();
        audit = mock(AuditRecorder.class);
        var clock = PostgresTestDatabase.CLOCK;
        franchiseStore = new JdbcFranchiseStore(db.jdbc(), clock);
        feeStore = new JdbcFeeScheduleStore(db.jdbc(), db.transaction(), clock);
        planStore = new JdbcCommissionPlanStore(db.jdbc(), db.transaction(), clock);
        referralStore = new JdbcReferralPlanStore(db.jdbc(), db.transaction(), clock);
        payoutRuleStore = new JdbcPayoutRuleStore(db.jdbc(), db.transaction(), clock);
        ledgerStore = new JdbcLedgerStore(db.jdbc());
        var settings = new FranchiseSettings("RBM", 5, "FRANCHISE_OWNER", "FRANCHISE_AGENT", "INR");
        fees = new FeeScheduleService(feeStore, franchiseStore, TestSettings.core(), settings, audit, clock);
        plans = new CommissionPlanService(planStore, franchiseStore, TestSettings.core(), audit, clock);
        referrals = new ReferralPlanService(referralStore, franchiseStore, audit, clock);
        payoutRules = new PayoutRuleService(payoutRuleStore, franchiseStore, TestSettings.core(), settings, audit, clock);
        resolver = new RuleResolver(feeStore, planStore, referralStore, payoutRuleStore);
        resolve = new RuleResolveService(resolver, clock);
        franchiseStore.insert(A, "f1", "RBM-00001", "owner-1");
        franchiseStore.insert(B, "f2", "RBM-00001", "owner-2");
    }

    // ---- helpers ----

    private static FeeTermsDraft fixedFee(String amount, GstTreatment gst, Integer rateBp) {
        return new FeeTermsDraft(FeeValueType.FIXED, new BigDecimal(amount), null, null, null, null, gst, rateBp);
    }

    private static FeeScheduleUseCase.Command fee(RuleScope scope, String amount, String from, String to, Long version) {
        return new FeeScheduleUseCase.Command(scope, fixedFee(amount, GstTreatment.INCLUSIVE, null), null, null, null, LocalDate.parse(from),
                to == null ? null : LocalDate.parse(to), version);
    }

    private static CommissionPlanUseCase.Command plan(RuleScope scope, String from, String to, Long version, PlanLine... lines) {
        return new CommissionPlanUseCase.Command(scope, LocalDate.parse(from), to == null ? null : LocalDate.parse(to), GstTreatment.INCLUSIVE, null, null, null, null,
                null, null, null, List.of(lines), version);
    }

    private static PlanLine[] defaultLines(int ownerBp) {
        return new PlanLine[] {new PlanLine(CommissionParty.PLATFORM, 10000 - ownerBp), new PlanLine(CommissionParty.OWNER, ownerBp)};
    }

    private static void assertKind(Runnable action, Kind kind) {
        assertThatThrownBy(action::run).isInstanceOf(FranchiseException.class).satisfies(e -> assertThat(((FranchiseException) e).kind()).isEqualTo(kind));
    }

    // ---- fee schedule ----

    @Test
    void aFeeRowIsStoredWithTheDefaultGstRateAndAgentCapFromTheSettingsAndAuditedAsCreated() {
        FeeSchedule saved = fees.create(A, ADMIN, fee(RuleScope.ofCity("blr", "ride"), "100000", "2026-01-01", null, null));

        assertThat(saved.scope()).isEqualTo(RuleScope.ofCity("BLR", "RIDE"));
        assertThat(saved.terms().gstTreatment()).isEqualTo(GstTreatment.INCLUSIVE);
        assertThat(saved.terms().gstRateBp()).isEqualTo(1800);
        assertThat(saved.maxAgents()).isEqualTo(20);
        assertThat(saved.currency()).isEqualTo("INR");
        assertThat(saved.scheduleVersion()).isEqualTo(1);
        assertThat(saved.version()).isZero();
        verify(audit).record(argThat(c -> c.action().equals("FEE_SCHEDULE_CREATED") && c.tenantId().equals(A) && c.actorUserId().equals(ADMIN)
                && c.subjectId().equals(saved.id()) && c.before() == null && c.after() != null));
    }

    @Test
    void anExplicitGstRateIsKeptSoALaterSettingChangeNeverAltersTheRow() {
        FeeSchedule saved = fees.create(A, ADMIN, new FeeScheduleUseCase.Command(RuleScope.platform(), fixedFee("500", GstTreatment.EXCLUSIVE, 1200), "usd", 5, 50,
                LocalDate.parse("2026-01-01"), null, null));

        assertThat(saved.terms().gstRateBp()).isEqualTo(1200);
        assertThat(saved.currency()).isEqualTo("USD");
        assertThat(saved.maxAgents()).isEqualTo(5);
        assertThat(saved.maxMembers()).isEqualTo(50);
        assertThat(feeStore.find(A, saved.id())).get().isEqualTo(saved);
    }

    @Test
    void overlappingPeriodsInOneScopeAreRefusedButAdjacentOnesAndOtherScopesAndOrganizationsAreFine() {
        RuleScope scope = RuleScope.ofCity("BLR", "RIDE");
        fees.create(A, ADMIN, fee(scope, "100000", "2026-01-01", "2026-06-30", null));

        assertKind(() -> fees.create(A, ADMIN, fee(scope, "90000", "2026-06-30", null, null)), Kind.CONFLICT);
        assertKind(() -> fees.create(A, ADMIN, fee(scope, "90000", "2025-01-01", "2026-01-01", null)), Kind.CONFLICT);
        FeeSchedule next = fees.create(A, ADMIN, fee(scope, "120000", "2026-07-01", null, null));
        assertThat(next.scheduleVersion()).isEqualTo(2);
        assertKind(() -> fees.create(A, ADMIN, fee(scope, "1", "2030-01-01", null, null)), Kind.CONFLICT);

        fees.create(A, ADMIN, fee(RuleScope.ofCity("MYS", "RIDE"), "70000", "2026-01-01", null, null));
        fees.create(B, ADMIN, fee(scope, "80000", "2026-01-01", null, null));
        assertThat(fees.list(A, ScopeFilter.any(), new Paging.Query(0, 50)).totalElements()).isEqualTo(3);
        assertThat(fees.list(B, ScopeFilter.any(), new Paging.Query(0, 50)).totalElements()).isEqualTo(1);
    }

    @Test
    void aFeeRowThatHasNotStartedCanBeEditedOneInForceOnlyClosedAndAStaleVersionIsRefused() {
        RuleScope scope = RuleScope.ofVertical("RIDE");
        FeeSchedule inForce = fees.create(A, ADMIN, fee(scope, "100000", "2026-01-01", null, null));
        FeeSchedule future = fees.create(A, ADMIN, new FeeScheduleUseCase.Command(RuleScope.ofVertical("FOOD"), fixedFee("50000", GstTreatment.INCLUSIVE, null), null, null,
                null, LocalDate.parse("2027-01-01"), null, null));

        FeeSchedule edited = fees.update(A, ADMIN, future.id(), fee(RuleScope.platform(), "55000", "2027-02-01", null, future.version()));
        assertThat(edited.terms().fixedAmount()).isEqualByComparingTo("55000.00");
        assertThat(edited.scope()).isEqualTo(RuleScope.ofVertical("FOOD"));
        assertThat(edited.version()).isEqualTo(1);
        assertKind(() -> fees.update(A, ADMIN, future.id(), fee(RuleScope.platform(), "56000", "2027-02-01", null, future.version())), Kind.CONFLICT);

        assertKind(() -> fees.update(A, ADMIN, inForce.id(), fee(scope, "1", "2026-01-01", null, inForce.version())), Kind.CONFLICT);
        FeeSchedule closed = fees.update(A, ADMIN, inForce.id(), fee(scope, "100000", "2026-01-01", "2026-12-31", inForce.version()));
        assertThat(closed.effectiveTo()).isEqualTo(LocalDate.parse("2026-12-31"));
        assertThat(closed.terms().fixedAmount()).isEqualByComparingTo("100000.00");
        verify(audit).record(argThat(c -> c.action().equals("FEE_SCHEDULE_UPDATED") && c.subjectId().equals(inForce.id()) && c.before() != null && c.after() != null));
    }

    @Test
    void changingAFeeNeedsTheVersionAndAKnownRowInTheSameOrganization() {
        FeeSchedule saved = fees.create(A, ADMIN, fee(RuleScope.platform(), "100", "2027-01-01", null, null));

        assertKind(() -> fees.update(A, ADMIN, saved.id(), fee(RuleScope.platform(), "200", "2027-01-01", null, null)), Kind.INVALID);
        assertKind(() -> fees.update(A, ADMIN, "missing", fee(RuleScope.platform(), "200", "2027-01-01", null, 0L)), Kind.NOT_FOUND);
        assertKind(() -> fees.update(B, ADMIN, saved.id(), fee(RuleScope.platform(), "200", "2027-01-01", null, 0L)), Kind.NOT_FOUND);
        assertKind(() -> fees.update(A, ADMIN, saved.id(), fee(RuleScope.platform(), "200", "2027-01-01", "2026-01-01", 0L)), Kind.INVALID);
        assertKind(() -> fees.create(A, ADMIN, new FeeScheduleUseCase.Command(RuleScope.ofFranchise("f2", null), fixedFee("1", GstTreatment.NOT_APPLICABLE, null), null, null, null,
                LocalDate.parse("2026-01-01"), null, null)), Kind.NOT_FOUND);
        assertKind(() -> fees.create(A, ADMIN, new FeeScheduleUseCase.Command(null, fixedFee("1", GstTreatment.NOT_APPLICABLE, null), null, null, null,
                LocalDate.parse("2026-01-01"), null, null)), Kind.INVALID);
        assertKind(() -> fees.create(A, ADMIN, new FeeScheduleUseCase.Command(RuleScope.platform(), null, null, null, null, LocalDate.parse("2026-01-01"), null, null)),
                Kind.INVALID);
        assertKind(() -> fees.create(A, ADMIN, new FeeScheduleUseCase.Command(RuleScope.platform(), fixedFee("1", GstTreatment.NOT_APPLICABLE, null), "XXQ", null, null,
                LocalDate.parse("2026-01-01"), null, null)), Kind.INVALID);
        assertKind(() -> fees.create(A, ADMIN, new FeeScheduleUseCase.Command(RuleScope.platform(), fixedFee("1", GstTreatment.NOT_APPLICABLE, null), null, 0, null,
                LocalDate.parse("2026-01-01"), null, null)), Kind.INVALID);
    }

    @Test
    void twoEditorsOfTheSameVersionCannotBothWin() {
        FeeSchedule saved = fees.create(A, ADMIN, fee(RuleScope.platform(), "100", "2027-01-01", null, null));
        FeeSchedule stale = saved;

        fees.update(A, ADMIN, saved.id(), fee(RuleScope.platform(), "110", "2027-01-01", null, saved.version()));

        assertKind(() -> fees.update(A, ADMIN, stale.id(), fee(RuleScope.platform(), "120", "2027-01-01", null, stale.version())), Kind.CONFLICT);
    }

    @Test
    void listsFilterByScopeAndDayAndPageWithAStableOrder() {
        fees.create(A, ADMIN, fee(RuleScope.ofVertical("RIDE"), "1", "2026-01-01", "2026-06-30", null));
        fees.create(A, ADMIN, fee(RuleScope.ofVertical("RIDE"), "2", "2026-07-01", null, null));
        fees.create(A, ADMIN, fee(RuleScope.ofVertical("FOOD"), "3", "2026-01-01", null, null));
        fees.create(A, ADMIN, fee(RuleScope.platform(), "4", "2026-01-01", null, null));
        fees.create(A, ADMIN, fee(RuleScope.ofFranchise("f1", null), "5", "2026-01-01", null, null));

        assertThat(fees.list(A, new ScopeFilter(ScopeLevel.VERTICAL, null, null, null, null), new Paging.Query(0, 50)).items()).hasSize(3);
        assertThat(fees.list(A, new ScopeFilter(null, null, null, "ride", null), new Paging.Query(0, 50)).items()).extracting(FeeSchedule::scheduleVersion)
                .containsExactly(2, 1);
        assertThat(fees.list(A, new ScopeFilter(null, null, null, "RIDE", TODAY), new Paging.Query(0, 50)).items()).extracting(FeeSchedule::scheduleVersion)
                .containsExactly(2);
        assertThat(fees.list(A, new ScopeFilter(null, "f1", null, null, null), new Paging.Query(0, 50)).items()).hasSize(1);
        assertThat(fees.list(A, new ScopeFilter(null, null, "BLR", null, null), new Paging.Query(0, 50)).items()).isEmpty();
        Paging.Result<FeeSchedule> first = fees.list(A, ScopeFilter.any(), new Paging.Query(0, 2));
        Paging.Result<FeeSchedule> second = fees.list(A, ScopeFilter.any(), new Paging.Query(1, 2));
        assertThat(first.totalElements()).isEqualTo(5);
        assertThat(first.items()).hasSize(2);
        assertThat(second.items()).extracting(FeeSchedule::id).doesNotContainAnyElementsOf(first.items().stream().map(FeeSchedule::id).toList());
    }

    // ---- precedence and effective dating ----

    @Test
    void theMostSpecificScopeWinsAndTheScopeItCameFromIsReported() {
        fees.create(A, ADMIN, fee(RuleScope.platform(), "1000", "2026-01-01", null, null));
        assertThat(resolve.resolve(A, RuleResolveUseCase.Kind.FEE_SCHEDULE, "f1", "BLR", "RIDE", null).scope().level()).isEqualTo(ScopeLevel.PLATFORM);

        fees.create(A, ADMIN, fee(RuleScope.ofVertical("RIDE"), "2000", "2026-01-01", null, null));
        assertThat(resolve.resolve(A, RuleResolveUseCase.Kind.FEE_SCHEDULE, "f1", "BLR", "RIDE", null).scope().level()).isEqualTo(ScopeLevel.VERTICAL);
        assertThat(resolve.resolve(A, RuleResolveUseCase.Kind.FEE_SCHEDULE, "f1", "BLR", "FOOD", null).scope().level()).isEqualTo(ScopeLevel.PLATFORM);

        fees.create(A, ADMIN, fee(RuleScope.ofCity("BLR", "RIDE"), "3000", "2026-01-01", null, null));
        assertThat(resolve.resolve(A, RuleResolveUseCase.Kind.FEE_SCHEDULE, "f1", "BLR", "RIDE", null).scope().level()).isEqualTo(ScopeLevel.CITY_VERTICAL);
        assertThat(resolve.resolve(A, RuleResolveUseCase.Kind.FEE_SCHEDULE, "f1", "MYS", "RIDE", null).scope().level()).isEqualTo(ScopeLevel.VERTICAL);

        fees.create(A, ADMIN, fee(RuleScope.ofFranchise("f1", null), "4000", "2026-01-01", null, null));
        var franchiseWide = resolve.resolve(A, RuleResolveUseCase.Kind.FEE_SCHEDULE, "f1", "BLR", "RIDE", null);
        assertThat(franchiseWide.scope()).isEqualTo(RuleScope.ofFranchise("f1", null));
        assertThat(((FeeSchedule) franchiseWide.rule()).terms().fixedAmount()).isEqualByComparingTo("4000");

        fees.create(A, ADMIN, fee(RuleScope.ofFranchise("f1", "RIDE"), "5000", "2026-01-01", null, null));
        assertThat(resolve.resolve(A, RuleResolveUseCase.Kind.FEE_SCHEDULE, "f1", "BLR", "RIDE", null).scope()).isEqualTo(RuleScope.ofFranchise("f1", "RIDE"));
        assertThat(resolve.resolve(A, RuleResolveUseCase.Kind.FEE_SCHEDULE, "f1", "BLR", "FOOD", null).scope()).isEqualTo(RuleScope.ofFranchise("f1", null));
    }

    @Test
    void resolutionIsEffectiveDatedAndOrganizationScoped() {
        fees.create(A, ADMIN, fee(RuleScope.ofVertical("RIDE"), "1000", "2026-01-01", "2026-06-30", null));
        fees.create(A, ADMIN, fee(RuleScope.ofVertical("RIDE"), "2000", "2026-07-01", null, null));

        var early = resolve.resolve(A, RuleResolveUseCase.Kind.FEE_SCHEDULE, null, null, "RIDE", LocalDate.parse("2026-03-01"));
        var late = resolve.resolve(A, RuleResolveUseCase.Kind.FEE_SCHEDULE, null, null, "RIDE", LocalDate.parse("2026-08-01"));
        assertThat(((FeeSchedule) early.rule()).terms().fixedAmount()).isEqualByComparingTo("1000");
        assertThat(((FeeSchedule) late.rule()).terms().fixedAmount()).isEqualByComparingTo("2000");
        assertThat(early.date()).isEqualTo(LocalDate.parse("2026-03-01"));

        assertKind(() -> resolve.resolve(A, RuleResolveUseCase.Kind.FEE_SCHEDULE, null, null, "RIDE", LocalDate.parse("2025-01-01")), Kind.NOT_FOUND);
        assertKind(() -> resolve.resolve(B, RuleResolveUseCase.Kind.FEE_SCHEDULE, null, null, "RIDE", null), Kind.NOT_FOUND);
        assertThat(resolve.resolve(A, RuleResolveUseCase.Kind.FEE_SCHEDULE, null, null, "RIDE", null).date()).isEqualTo(TODAY);
    }

    // ---- commission plans ----

    @Test
    void aPlanIsStoredWithItsLinesDefaultsAndTheNextVersionOfItsScope() {
        RuleScope scope = RuleScope.ofVertical("RIDE");
        CommissionPlanStore.Stored first = plans.create(A, ADMIN, plan(scope, "2026-01-01", "2026-06-30", null,
                new PlanLine(CommissionParty.MEMBER_CASHBACK, 5000), new PlanLine(CommissionParty.AGENT, 1500), new PlanLine(CommissionParty.OWNER, 3500)));
        CommissionPlanStore.Stored second = plans.create(A, ADMIN, plan(scope, "2026-07-01", null, null, defaultLines(4000)));

        CommissionPlan p = first.plan();
        assertThat(p.version()).isEqualTo(1);
        assertThat(second.plan().version()).isEqualTo(2);
        assertThat(p.gstRateBp()).isEqualTo(1800);
        assertThat(p.roundingMode()).isEqualTo(RoundingMode.HALF_UP);
        assertThat(p.remainderParty()).isEqualTo(CommissionParty.OWNER);
        assertThat(p.cashbackCondition()).isEqualTo(CashbackCondition.ALWAYS);
        assertThat(p.unearnedCashbackParty()).isEqualTo(CommissionParty.PLATFORM);
        assertThat(p.agentMinBp()).isEqualTo(1000);
        assertThat(p.agentMaxBp()).isEqualTo(2000);
        assertThat(second.plan().agentMinBp()).isNull();
        assertThat(p.lines()).extracting(PlanLine::party).containsExactly(CommissionParty.AGENT, CommissionParty.MEMBER_CASHBACK, CommissionParty.OWNER);
        assertThat(first.version()).isZero();
        verify(audit).record(argThat(c -> c.action().equals("COMMISSION_PLAN_CREATED") && c.subjectId().equals(p.id())));
    }

    @Test
    void aPlanWhoseLinesDoNotAddUpOrWhosePeriodOverlapsIsRefusedAndNothingIsStored() {
        RuleScope scope = RuleScope.ofVertical("RIDE");
        plans.create(A, ADMIN, plan(scope, "2026-01-01", null, null, defaultLines(4000)));

        assertKind(() -> plans.create(A, ADMIN, plan(scope, "2027-01-01", null, null, new PlanLine(CommissionParty.OWNER, 9999))), Kind.INVALID);
        assertKind(() -> plans.create(A, ADMIN, plan(scope, "2027-01-01", null, null, defaultLines(4000))), Kind.CONFLICT);
        assertKind(() -> plans.create(A, ADMIN, plan(RuleScope.ofFranchise("nope", null), "2027-01-01", null, null, defaultLines(4000))), Kind.NOT_FOUND);
        assertKind(() -> plans.create(A, ADMIN, new CommissionPlanUseCase.Command(scope, LocalDate.parse("2030-01-01"), null, null, null, null, null, null, null, null, null,
                List.of(), null)), Kind.INVALID);
        assertKind(() -> plans.create(A, ADMIN, new CommissionPlanUseCase.Command(scope, LocalDate.parse("2030-01-01"), null, null, null, null, null, null, null, null, null,
                null, null)), Kind.INVALID);
        assertKind(() -> plans.create(A, ADMIN, new CommissionPlanUseCase.Command(null, LocalDate.parse("2030-01-01"), null, null, null, null, null, null, null, null, null,
                List.of(new PlanLine(CommissionParty.OWNER, 10000)), null)), Kind.INVALID);
        assertThat(plans.list(A, ScopeFilter.any(), new Paging.Query(0, 10)).totalElements()).isEqualTo(1);
        long lines = db.jdbc().getJdbcTemplate().queryForObject("select count(*) from commission_plan_line", Long.class);
        assertThat(lines).isEqualTo(2);
    }

    @Test
    void aPlanInForceCanOnlyBeClosedAndAPlanThatHasNotStartedCanBeRewrittenWithItsLines() {
        RuleScope scope = RuleScope.ofCity("BLR", "RIDE");
        CommissionPlanStore.Stored inForce = plans.create(A, ADMIN, plan(scope, "2026-01-01", null, null, defaultLines(4000)));
        CommissionPlanStore.Stored future = plans.create(A, ADMIN, plan(RuleScope.ofVertical("FOOD"), "2027-01-01", null, null, defaultLines(4000)));

        assertKind(() -> plans.update(A, ADMIN, inForce.plan().id(), plan(scope, "2026-01-01", null, inForce.version(), defaultLines(3000))), Kind.CONFLICT);
        CommissionPlanStore.Stored closed = plans.update(A, ADMIN, inForce.plan().id(), plan(scope, "2026-01-01", "2026-12-31", inForce.version(), defaultLines(4000)));
        assertThat(closed.plan().effectiveTo()).isEqualTo(LocalDate.parse("2026-12-31"));
        assertThat(closed.version()).isEqualTo(1);

        CommissionPlanStore.Stored rewritten = plans.update(A, ADMIN, future.plan().id(), plan(RuleScope.platform(), "2027-02-01", null, future.version(),
                new PlanLine(CommissionParty.PLATFORM, 2000), new PlanLine(CommissionParty.OWNER, 8000)));
        assertThat(rewritten.plan().lines()).extracting(PlanLine::basisPoints).containsExactly(8000, 2000);
        assertThat(plans.get(A, future.plan().id()).plan().effectiveFrom()).isEqualTo(LocalDate.parse("2027-02-01"));
        assertKind(() -> plans.update(A, ADMIN, future.plan().id(), plan(RuleScope.platform(), "2027-02-01", null, future.version(), defaultLines(4000))), Kind.CONFLICT);
        assertKind(() -> plans.update(A, ADMIN, "missing", plan(scope, "2027-02-01", null, 0L, defaultLines(4000))), Kind.NOT_FOUND);
        assertKind(() -> plans.get(B, future.plan().id()), Kind.NOT_FOUND);
        assertKind(() -> plans.update(A, ADMIN, future.plan().id(), plan(scope, "2027-02-01", null, null, defaultLines(4000))), Kind.INVALID);
    }

    @Test
    void plansOfAnotherOrganizationAreInvisible() {
        plans.create(A, ADMIN, plan(RuleScope.ofVertical("RIDE"), "2026-01-01", null, null, defaultLines(4000)));
        plans.create(B, ADMIN, plan(RuleScope.ofVertical("RIDE"), "2026-01-01", null, null, defaultLines(2000)));

        assertThat(plans.list(A, ScopeFilter.any(), new Paging.Query(0, 10)).items()).singleElement()
                .satisfies(s -> assertThat(s.plan().lines()).extracting(PlanLine::basisPoints).containsExactly(4000, 6000));
        assertThat(planStore.findEffective("org-c", RuleScope.ofVertical("RIDE"), TODAY)).isEmpty();
        assertThat(planStore.findEffective(A, "RIDE", TODAY)).isPresent();
    }

    @Test
    void thePlanForAFranchiseOverridesTheVerticalPlanAndTheLedgerKeepsThePlanVersionItUsed() {
        plans.create(A, ADMIN, plan(RuleScope.ofVertical("RIDE"), "2026-01-01", null, null, defaultLines(3500)));
        CommissionPlanStore.Stored special = plans.create(A, ADMIN, plan(RuleScope.ofFranchise("f1", "RIDE"), "2026-01-01", null, null, defaultLines(8000)));
        var ledgerService = new CommissionLedgerService(resolver, ledgerStore, franchiseStore, db.transaction(), PostgresTestDatabase.CLOCK, TestSettings.core());
        PostCommand command = new PostCommand(A, "f1", "evt-1", "DRIVER_DAILY_SUBSCRIPTION", "RIDE", new BigDecimal("100"), "INR", TODAY,
                Map.of(CommissionParty.OWNER, "owner-1"), 0);

        ledgerService.post(command);

        List<LedgerEntry> entries = ledgerStore.entriesOfEvent(A, "evt-1");
        assertThat(entries).extracting(LedgerEntry::planId).containsOnly(special.plan().id());
        assertThat(entries).extracting(LedgerEntry::planVersion).containsOnly(1);
        BigDecimal owner = entries.stream().filter(e -> e.party() == CommissionParty.OWNER).map(LedgerEntry::amount).findFirst().orElseThrow();
        assertThat(owner).isEqualByComparingTo("67.80");

        // a later plan for the same scope is a new version; the entry already posted keeps the version it was computed with
        plans.update(A, ADMIN, special.plan().id(), plan(RuleScope.ofFranchise("f1", "RIDE"), "2026-01-01", "2026-10-31", special.version(), defaultLines(8000)));
        plans.create(A, ADMIN, plan(RuleScope.ofFranchise("f1", "RIDE"), "2026-11-01", null, null, defaultLines(5000)));
        ledgerService.post(new PostCommand(A, "f1", "evt-2", "DRIVER_DAILY_SUBSCRIPTION", "RIDE", new BigDecimal("100"), "INR", LocalDate.parse("2026-11-05"),
                Map.of(CommissionParty.OWNER, "owner-1"), 0));

        assertThat(ledgerStore.entriesOfEvent(A, "evt-1")).extracting(LedgerEntry::planVersion).containsOnly(1);
        assertThat(ledgerStore.entriesOfEvent(A, "evt-2")).extracting(LedgerEntry::planVersion).containsOnly(2);
    }

    // ---- referral plans and referral in the ledger ----

    @Test
    void aReferralPlanIsStoredAndUsedByTheLedgerInsteadOfTheDefault() {
        plans.create(A, ADMIN, plan(RuleScope.ofVertical("RIDE"), "2026-01-01", null, null, defaultLines(5000)));
        ReferralPlan plan = referrals.create(A, ADMIN, new ReferralPlanUseCase.Command(RuleScope.ofFranchise("f1", null), ReferralRate.percentage(1000), 3,
                LocalDate.parse("2026-01-01"), null, null));
        assertThat(plan.levels()).isEqualTo(1);
        assertThat(plan.ruleVersion()).isEqualTo(1);
        assertThat(plan.maxReferralsPerMember()).isEqualTo(3);
        var ledgerService = new CommissionLedgerService(resolver, ledgerStore, franchiseStore, db.transaction(), PostgresTestDatabase.CLOCK, TestSettings.core());

        ledgerService.post(new PostCommand(A, "f1", "evt-r", "DRIVER_DAILY_SUBSCRIPTION", "RIDE", new BigDecimal("100"), "INR", TODAY,
                Map.of(CommissionParty.OWNER, "owner-1", CommissionParty.REFERRER, "ref-1"), 0));

        BigDecimal referrer = ledgerStore.entriesOfEvent(A, "evt-r").stream().filter(e -> e.party() == CommissionParty.REFERRER).map(LedgerEntry::amount).findFirst().orElseThrow();
        assertThat(referrer).isEqualByComparingTo("8.48");
        verify(audit).record(argThat(c -> c.action().equals("REFERRAL_PLAN_CREATED")));
    }

    @Test
    void withNoReferralPlanTheDefaultSettingApplies() {
        plans.create(A, ADMIN, plan(RuleScope.ofVertical("RIDE"), "2026-01-01", null, null, defaultLines(5000)));
        var ledgerService = new CommissionLedgerService(resolver, ledgerStore, franchiseStore, db.transaction(), PostgresTestDatabase.CLOCK, TestSettings.core());

        ledgerService.post(new PostCommand(A, "f1", "evt-n", "DRIVER_DAILY_SUBSCRIPTION", "RIDE", new BigDecimal("100"), "INR", TODAY,
                Map.of(CommissionParty.OWNER, "owner-1", CommissionParty.REFERRER, "ref-1"), 0));

        assertThat(ledgerStore.entriesOfEvent(A, "evt-n")).extracting(LedgerEntry::party).doesNotContain(CommissionParty.REFERRER);
    }

    @Test
    void referralPlansFollowTheSameEditAndOverlapRules() {
        RuleScope scope = RuleScope.ofVertical("RIDE");
        ReferralPlan inForce = referrals.create(A, ADMIN, new ReferralPlanUseCase.Command(scope,
                new ReferralRate(FeeValueType.FIXED, 0, new BigDecimal("5"), null, null), null, LocalDate.parse("2026-01-01"), null, null));

        assertKind(() -> referrals.create(A, ADMIN, new ReferralPlanUseCase.Command(scope, ReferralRate.percentage(100), null, LocalDate.parse("2026-06-01"), null, null)),
                Kind.CONFLICT);
        assertKind(() -> referrals.update(A, ADMIN, inForce.id(), new ReferralPlanUseCase.Command(scope, ReferralRate.percentage(100), null, LocalDate.parse("2026-01-01"), null,
                inForce.version())), Kind.CONFLICT);
        ReferralPlan closed = referrals.update(A, ADMIN, inForce.id(), new ReferralPlanUseCase.Command(scope, inForce.rate(), null, LocalDate.parse("2026-01-01"),
                LocalDate.parse("2026-12-31"), inForce.version()));
        assertThat(closed.effectiveTo()).isEqualTo(LocalDate.parse("2026-12-31"));
        assertThat(referrals.list(A, ScopeFilter.any(), new Paging.Query(0, 10)).items()).hasSize(1);
        assertThat(referrals.list(B, ScopeFilter.any(), new Paging.Query(0, 10)).items()).isEmpty();
        assertKind(() -> referrals.create(A, ADMIN, new ReferralPlanUseCase.Command(scope, null, null, LocalDate.parse("2030-01-01"), null, null)), Kind.INVALID);
        assertKind(() -> referrals.create(A, ADMIN, new ReferralPlanUseCase.Command(null, ReferralRate.NONE, null, LocalDate.parse("2030-01-01"), null, null)), Kind.INVALID);
        assertKind(() -> referrals.create(A, ADMIN, new ReferralPlanUseCase.Command(RuleScope.ofFranchise("nope", null), ReferralRate.NONE, null,
                LocalDate.parse("2030-01-01"), null, null)), Kind.NOT_FOUND);
        assertKind(() -> referrals.update(A, ADMIN, "missing", new ReferralPlanUseCase.Command(scope, ReferralRate.NONE, null, LocalDate.parse("2030-01-01"), null, 0L)), Kind.NOT_FOUND);
        assertKind(() -> new ReferralPlan("x", A, scope, ReferralRate.NONE, 2, null, 1, TODAY, null, 0), Kind.INVALID);
        assertKind(() -> new ReferralPlan("x", A, scope, ReferralRate.NONE, 1, 0, 1, TODAY, null, 0), Kind.INVALID);
    }

    // ---- payout rules ----

    @Test
    void aPayoutRuleNeedsAMinimumOrAFeeAndAPercentageFeeIsOfThePayoutAmount() {
        RuleScope scope = RuleScope.platform();
        FeeTermsDraft percent = new FeeTermsDraft(FeeValueType.PERCENTAGE, null, 200, PercentageBase.PAYOUT_AMOUNT, new BigDecimal("5"), new BigDecimal("50"),
                GstTreatment.EXCLUSIVE, null);

        PayoutRule rule = payoutRules.create(A, ADMIN, new PayoutRuleUseCase.Command(scope, new BigDecimal("100"), percent, null, LocalDate.parse("2026-01-01"), null, null));

        assertThat(rule.minimumAmount()).isEqualByComparingTo("100.00");
        assertThat(rule.fee().gstRateBp()).isEqualTo(1800);
        assertThat(rule.currency()).isEqualTo("INR");
        assertKind(() -> payoutRules.create(A, ADMIN, new PayoutRuleUseCase.Command(RuleScope.ofVertical("X"), null, null, null, LocalDate.parse("2026-01-01"), null, null)),
                Kind.INVALID);
        assertKind(() -> payoutRules.create(A, ADMIN, new PayoutRuleUseCase.Command(RuleScope.ofVertical("X"), null,
                new FeeTermsDraft(FeeValueType.PERCENTAGE, null, 200, PercentageBase.GROSS_SUBSCRIPTION, null, null, GstTreatment.NOT_APPLICABLE, null), null,
                LocalDate.parse("2026-01-01"), null, null)), Kind.INVALID);
        assertKind(() -> payoutRules.create(A, ADMIN, new PayoutRuleUseCase.Command(RuleScope.ofVertical("X"), new BigDecimal("-1"), null, null, LocalDate.parse("2026-01-01"),
                null, null)), Kind.INVALID);
        assertKind(() -> payoutRules.create(A, ADMIN, new PayoutRuleUseCase.Command(null, new BigDecimal("1"), null, null, LocalDate.parse("2026-01-01"), null, null)), Kind.INVALID);
        assertKind(() -> payoutRules.create(A, ADMIN, new PayoutRuleUseCase.Command(RuleScope.ofFranchise("nope", null), new BigDecimal("1"), null, null,
                LocalDate.parse("2026-01-01"), null, null)), Kind.NOT_FOUND);
    }

    @Test
    void payoutRulesFollowTheEditOverlapAndIsolationRules() {
        RuleScope scope = RuleScope.ofFranchise("f1", null);
        PayoutRule rule = payoutRules.create(A, ADMIN, new PayoutRuleUseCase.Command(scope, new BigDecimal("100"), null, "inr", LocalDate.parse("2026-01-01"), null, null));

        assertKind(() -> payoutRules.create(A, ADMIN, new PayoutRuleUseCase.Command(scope, new BigDecimal("50"), null, null, LocalDate.parse("2026-06-01"), null, null)),
                Kind.CONFLICT);
        assertKind(() -> payoutRules.update(A, ADMIN, rule.id(), new PayoutRuleUseCase.Command(scope, new BigDecimal("200"), null, null, LocalDate.parse("2026-01-01"), null,
                rule.version())), Kind.CONFLICT);
        PayoutRule closed = payoutRules.update(A, ADMIN, rule.id(), new PayoutRuleUseCase.Command(scope, new BigDecimal("100"), null, null, LocalDate.parse("2026-01-01"),
                LocalDate.parse("2026-11-30"), rule.version()));
        assertThat(closed.effectiveTo()).isEqualTo(LocalDate.parse("2026-11-30"));
        assertThat(resolve.resolve(A, RuleResolveUseCase.Kind.PAYOUT_RULE, "f1", null, null, null).scope()).isEqualTo(scope);
        assertKind(() -> resolve.resolve(B, RuleResolveUseCase.Kind.PAYOUT_RULE, "f1", null, null, null), Kind.NOT_FOUND);
        assertKind(() -> payoutRules.update(A, ADMIN, "missing", new PayoutRuleUseCase.Command(scope, new BigDecimal("1"), null, null, LocalDate.parse("2026-01-01"), null, 0L)),
                Kind.NOT_FOUND);
        assertThat(payoutRules.list(A, ScopeFilter.any(), new Paging.Query(0, 10)).items()).hasSize(1);
        assertThat(payoutRules.list(B, ScopeFilter.any(), new Paging.Query(0, 10)).items()).isEmpty();
    }

    @Test
    void eachRuleCanBeReadByIdInItsOwnOrganizationOnly() {
        FeeSchedule fee = fees.create(A, ADMIN, fee(RuleScope.platform(), "100", "2027-01-01", null, null));
        ReferralPlan referral = referrals.create(A, ADMIN, new ReferralPlanUseCase.Command(RuleScope.ofVertical("RIDE"), ReferralRate.percentage(500), null,
                LocalDate.parse("2027-01-01"), null, null));
        PayoutRule payout = payoutRules.create(A, ADMIN, new PayoutRuleUseCase.Command(RuleScope.ofVertical("RIDE"), new BigDecimal("50"), null, null,
                LocalDate.parse("2027-01-01"), null, null));

        assertThat(fees.get(A, fee.id())).isEqualTo(fee);
        assertThat(referrals.get(A, referral.id()).rate()).isEqualTo(referral.rate());
        assertThat(payoutRules.get(A, payout.id()).minimumAmount()).isEqualByComparingTo("50.00");

        assertKind(() -> fees.get(B, fee.id()), Kind.NOT_FOUND);
        assertKind(() -> referrals.get(B, referral.id()), Kind.NOT_FOUND);
        assertKind(() -> payoutRules.get(B, payout.id()), Kind.NOT_FOUND);
        assertKind(() -> fees.get(A, "missing"), Kind.NOT_FOUND);
        assertKind(() -> referrals.get(A, "missing"), Kind.NOT_FOUND);
        assertKind(() -> payoutRules.get(A, "missing"), Kind.NOT_FOUND);
    }

    @Test
    void everyKindCanBeResolvedThroughTheSameEndpointLogic() {
        plans.create(A, ADMIN, plan(RuleScope.platform(), "2026-01-01", null, null, defaultLines(4000)));
        referrals.create(A, ADMIN, new ReferralPlanUseCase.Command(RuleScope.platform(), ReferralRate.percentage(500), null, LocalDate.parse("2026-01-01"), null, null));

        assertThat(resolve.resolve(A, RuleResolveUseCase.Kind.COMMISSION_PLAN, null, null, null, null).rule()).isInstanceOf(CommissionPlan.class);
        assertThat(resolve.resolve(A, RuleResolveUseCase.Kind.REFERRAL_PLAN, null, null, null, null).rule()).isInstanceOf(ReferralPlan.class);
        assertKind(() -> resolve.resolve(A, RuleResolveUseCase.Kind.PAYOUT_RULE, null, null, null, null), Kind.NOT_FOUND);
    }
}
