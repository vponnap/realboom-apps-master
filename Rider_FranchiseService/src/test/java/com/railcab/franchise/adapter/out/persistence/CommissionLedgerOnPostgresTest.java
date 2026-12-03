package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;

import com.railcab.franchise.application.CommissionLedgerService;
import com.railcab.franchise.application.RuleResolver;
import com.railcab.franchise.application.CommissionLedgerUseCase.PostCommand;
import com.railcab.franchise.application.CommissionLedgerUseCase.Posting;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.CommissionPlan;
import com.railcab.franchise.domain.commission.CommissionPlan.PlanLine;
import com.railcab.franchise.domain.commission.LedgerEntry;
import com.railcab.franchise.support.PostgresTestDatabase;

/** The commission ledger end to end on a real PostgreSQL: posting, idempotency, reversals, append-only, and organizations kept apart. */
class CommissionLedgerOnPostgresTest {
    private static final String A = "org-a";
    private static final String B = "org-b";
    private static final LocalDate DAY = LocalDate.parse("2026-10-31");

    private PostgresTestDatabase db;
    private JdbcFranchiseStore franchises;
    private JdbcCommissionPlanStore plans;
    private JdbcLedgerStore ledger;
    private CommissionLedgerService service;

    @BeforeEach
    void setUp() {
        db = PostgresTestDatabase.fresh();
        franchises = new JdbcFranchiseStore(db.jdbc(), PostgresTestDatabase.CLOCK);
        plans = new JdbcCommissionPlanStore(db.jdbc(), db.transaction(), PostgresTestDatabase.CLOCK);
        ledger = new JdbcLedgerStore(db.jdbc());
        RuleResolver rules = new RuleResolver(new JdbcFeeScheduleStore(db.jdbc(), db.transaction(), PostgresTestDatabase.CLOCK), plans,
                new JdbcReferralPlanStore(db.jdbc(), db.transaction(), PostgresTestDatabase.CLOCK),
                new JdbcPayoutRuleStore(db.jdbc(), db.transaction(), PostgresTestDatabase.CLOCK));
        service = new CommissionLedgerService(rules, ledger, franchises, db.transaction(), PostgresTestDatabase.CLOCK, com.railcab.franchise.support.TestSettings.core());
        franchises.insert(A, "f1", "RBM-00001", "owner-1");
        franchises.insert(B, "f2", "RBM-00001", "owner-2");
        plans.save(ridePlan("plan-a", A, 1, LocalDate.parse("2026-01-01"), null));
        plans.save(ridePlan("plan-b", B, 1, LocalDate.parse("2026-01-01"), null));
    }

    private static CommissionPlan ridePlan(String id, String tenant, int version, LocalDate from, LocalDate to) {
        return new CommissionPlan(id, tenant, "RIDE", version, from, to, new BigDecimal("0.18"), true, RoundingMode.HALF_UP,
                CommissionParty.OWNER, List.of(new PlanLine(CommissionParty.MEMBER_CASHBACK, 5000), new PlanLine(CommissionParty.CUSTOMER_POOL, 500),
                        new PlanLine(CommissionParty.PLATFORM, 1000), new PlanLine(CommissionParty.REFERRER, 0), new PlanLine(CommissionParty.OWNER, 3500)));
    }

    private PostCommand command(String tenant, String franchise, String event, Map<CommissionParty, String> refs, int referralBp) {
        return new PostCommand(tenant, franchise, event, "DRIVER_DAILY_SUBSCRIPTION", "RIDE", new BigDecimal("100"), "INR", DAY, refs, referralBp);
    }

    @Test
    void aSubscriptionIsSharedAndEveryNonZeroShareIsRecordedUnderThePlanVersionThatWasUsed() {
        Posting posting = service.post(command(A, "f1", "evt-1", Map.of(CommissionParty.OWNER, "owner-1", CommissionParty.MEMBER_CASHBACK, "driver-9"), 0));

        assertThat(posting.duplicate()).isFalse();
        assertThat(posting.breakdown().base()).isEqualByComparingTo("84.75");
        assertThat(posting.entries()).extracting(LedgerEntry::party)
                .containsExactlyInAnyOrder(CommissionParty.MEMBER_CASHBACK, CommissionParty.CUSTOMER_POOL, CommissionParty.PLATFORM, CommissionParty.OWNER, CommissionParty.TAX);
        List<LedgerEntry> stored = ledger.entriesOfEvent(A, "evt-1");
        assertThat(stored).hasSize(5).allSatisfy(e -> {
            assertThat(e.planId()).isEqualTo("plan-a");
            assertThat(e.planVersion()).isEqualTo(1);
            assertThat(e.currency()).isEqualTo("INR");
            assertThat(e.franchiseId()).isEqualTo("f1");
            assertThat(e.postedAt()).isEqualTo(PostgresTestDatabase.NOW);
            assertThat(e.reversesEntryId()).isNull();
        });
        assertThat(stored.stream().filter(e -> e.party() == CommissionParty.OWNER).findFirst().orElseThrow().partyRef()).isEqualTo("owner-1");
        assertThat(stored.stream().filter(e -> e.party() == CommissionParty.MEMBER_CASHBACK).findFirst().orElseThrow().partyRef()).isEqualTo("driver-9");
        assertThat(stored.stream().filter(e -> e.party() == CommissionParty.PLATFORM).findFirst().orElseThrow().partyRef()).isEqualTo("PLATFORM");
        assertThat(stored.stream().map(LedgerEntry::amount).reduce(BigDecimal.ZERO, BigDecimal::add)).isEqualByComparingTo("100.00");
    }

    @Test
    void postingTheSameEventTwiceStoresItOnce() {
        service.post(command(A, "f1", "evt-1", Map.of(), 0));
        Posting again = service.post(command(A, "f1", "evt-1", Map.of(), 0));

        assertThat(again.duplicate()).isTrue();
        assertThat(again.entries()).isEmpty();
        assertThat(ledger.entriesOfEvent(A, "evt-1")).hasSize(5);
        assertThat(service.totals(A, "f1").get(CommissionParty.OWNER)).isEqualByComparingTo("29.65");
    }

    @Test
    void twoRacingPostsOfTheSameEventStoreItOnce() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            List<Callable<Posting>> calls = java.util.stream.IntStream.range(0, 4)
                    .<Callable<Posting>>mapToObj(i -> () -> service.post(command(A, "f1", "evt-race", Map.of(), 0))).toList();
            for (Future<Posting> result : pool.invokeAll(calls)) {
                result.get();
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(ledger.entriesOfEvent(A, "evt-race")).hasSize(5);
        assertThat(service.totals(A, "f1").values().stream().reduce(BigDecimal.ZERO, BigDecimal::add)).isEqualByComparingTo("100.00");
    }

    @Test
    void aReferrerIsPaidOutOfTheOwnersShareAndIsRecordedUnderTheirOwnReference() {
        Posting posting = service.post(command(A, "f1", "evt-ref", Map.of(CommissionParty.REFERRER, "ref-5"), 200));

        assertThat(posting.breakdown().amountOf(CommissionParty.REFERRER)).isEqualByComparingTo("1.70");
        assertThat(ledger.entriesOfEvent(A, "evt-ref")).filteredOn(e -> e.party() == CommissionParty.REFERRER)
                .singleElement().satisfies(e -> {
                    assertThat(e.partyRef()).isEqualTo("ref-5");
                    assertThat(e.amount()).isEqualByComparingTo("1.70");
                });
        assertThat(service.totals(A, "f1").get(CommissionParty.OWNER)).isEqualByComparingTo("27.95");
    }

    @Test
    void reversingAnEventPostsOppositeEntriesAndTheTotalsReturnToZero() {
        service.post(command(A, "f1", "evt-1", Map.of(), 0));

        List<LedgerEntry> reversals = service.reverse(A, "evt-1");

        assertThat(reversals).hasSize(5).allSatisfy(r -> {
            assertThat(r.eventId()).isEqualTo("reversal:evt-1");
            assertThat(r.reversesEntryId()).isNotNull();
        });
        assertThat(ledger.entriesOfEvent(A, "evt-1")).hasSize(5).allSatisfy(e -> assertThat(e.amount().signum()).isPositive());
        assertThat(service.totals(A, "f1").values()).allSatisfy(total -> assertThat(total).isEqualByComparingTo("0"));
        assertThat(ledger.originalsOfEvent(A, "reversal:evt-1")).isEmpty();
    }

    @Test
    void reversingTwiceStoresTheReversalOnlyOnce() {
        service.post(command(A, "f1", "evt-1", Map.of(), 0));
        service.reverse(A, "evt-1");

        assertThat(service.reverse(A, "evt-1")).isEmpty();
        assertThat(ledger.entriesOfEvent(A, "reversal:evt-1")).hasSize(5);
    }

    @Test
    void anEventThatWasNeverPostedCannotBeReversed() {
        assertThatThrownBy(() -> service.reverse(A, "nope")).isInstanceOf(FranchiseException.class)
                .extracting(e -> ((FranchiseException) e).kind()).isEqualTo(FranchiseException.Kind.NOT_FOUND);
    }

    @Test
    void entriesCanNeitherBeChangedNorDeletedNotEvenWithDirectSql() {
        service.post(command(A, "f1", "evt-1", Map.of(), 0));

        assertThatThrownBy(() -> db.jdbc().getJdbcTemplate().update("update ledger_entry set amount = 0")).isInstanceOf(DataAccessException.class)
                .hasMessageContaining("append-only");
        assertThatThrownBy(() -> db.jdbc().getJdbcTemplate().update("delete from ledger_entry")).isInstanceOf(DataAccessException.class)
                .hasMessageContaining("append-only");
        assertThat(ledger.entriesOfEvent(A, "evt-1")).hasSize(5);
    }

    @Test
    void anotherOrganizationNeitherSeesNorReversesNorPostsToTheFranchise() {
        service.post(command(A, "f1", "evt-1", Map.of(), 0));

        assertThat(ledger.entriesOfEvent(B, "evt-1")).isEmpty();
        assertThat(ledger.originalsOfEvent(B, "evt-1")).isEmpty();
        assertThat(service.totals(B, "f1")).isEmpty();
        assertThatThrownBy(() -> service.reverse(B, "evt-1")).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> service.post(command(B, "f1", "evt-x", Map.of(), 0))).isInstanceOf(FranchiseException.class)
                .hasMessageContaining("Franchise not found");
        assertThat(service.totals(A, "f1")).isNotEmpty();
    }

    @Test
    void theSameEventIdInTwoOrganizationsIsTwoSeparatePostings() {
        service.post(command(A, "f1", "shared-id", Map.of(), 0));
        Posting other = service.post(command(B, "f2", "shared-id", Map.of(), 0));

        assertThat(other.duplicate()).isFalse();
        assertThat(ledger.entriesOfEvent(A, "shared-id")).hasSize(5);
        assertThat(ledger.entriesOfEvent(B, "shared-id")).hasSize(5);
    }

    @Test
    void theNewestPlanInForceOnTheDayIsUsedAndAnOldEntryKeepsItsOwnVersion() {
        plans.save(new CommissionPlan("plan-a2", A, "RIDE", 2, LocalDate.parse("2026-11-01"), null, new BigDecimal("0.18"), true, RoundingMode.HALF_UP,
                CommissionParty.OWNER, List.of(new PlanLine(CommissionParty.PLATFORM, 2000), new PlanLine(CommissionParty.OWNER, 8000))));

        service.post(command(A, "f1", "evt-old", Map.of(), 0));
        Posting later = service.post(new PostCommand(A, "f1", "evt-new", "DRIVER_DAILY_SUBSCRIPTION", "RIDE", new BigDecimal("100"), "INR",
                LocalDate.parse("2026-11-02"), Map.of(), 0));

        assertThat(ledger.entriesOfEvent(A, "evt-old")).allSatisfy(e -> assertThat(e.planVersion()).isEqualTo(1));
        assertThat(later.entries()).allSatisfy(e -> assertThat(e.planVersion()).isEqualTo(2));
        assertThat(later.breakdown().amountOf(CommissionParty.PLATFORM)).isEqualByComparingTo("16.95");
    }

    @Test
    void aPlanVersionCannotBeSavedTwiceAndAnUnknownVerticalOrDayHasNoPlan() {
        assertThatThrownBy(() -> plans.save(ridePlan("plan-dup", A, 1, LocalDate.parse("2026-01-01"), null))).isInstanceOf(FranchiseException.class)
                .hasMessageContaining("version 1");
        assertThat(plans.findEffective(A, "FOOD", DAY)).isEmpty();
        assertThat(plans.findEffective(A, "RIDE", LocalDate.parse("2025-12-31"))).isEmpty();
        assertThat(plans.findEffective(B, "RIDE", DAY).orElseThrow().id()).isEqualTo("plan-b");
        assertThatThrownBy(() -> service.post(new PostCommand(A, "f1", "e", "T", "FOOD", BigDecimal.TEN, "INR", DAY, Map.of(), 0)))
                .isInstanceOf(FranchiseException.class).hasMessageContaining("No commission plan");
    }

    @Test
    void aPlanIsReadBackWithItsLinesRoundingModeAndLimits() {
        plans.save(new CommissionPlan("plan-lim", A, "MATRIMONY", 1, DAY, DAY.plusDays(10), new BigDecimal("0.1800"), false, RoundingMode.HALF_EVEN,
                CommissionParty.OWNER, List.of(new PlanLine(CommissionParty.AGENT, 1500, new BigDecimal("100.00"), new BigDecimal("5000.00")),
                        new PlanLine(CommissionParty.OWNER, 8500))));

        CommissionPlan read = plans.findEffective(A, "MATRIMONY", DAY.plusDays(10)).orElseThrow();

        assertThat(read.roundingMode()).isEqualTo(RoundingMode.HALF_EVEN);
        assertThat(read.gstInclusive()).isFalse();
        assertThat(read.effectiveTo()).isEqualTo(DAY.plusDays(10));
        assertThat(read.lines()).hasSize(2);
        assertThat(read.lines().stream().filter(l -> l.party() == CommissionParty.AGENT).findFirst().orElseThrow().maxAmount()).isEqualByComparingTo("5000.00");
        assertThat(plans.findEffective(A, "MATRIMONY", DAY.plusDays(11))).isEmpty();
    }

    @Test
    void theRequestIsCheckedBeforeAnythingIsCalculated() {
        assertThatThrownBy(() -> service.post(new PostCommand(A, "f1", " ", "T", "RIDE", BigDecimal.TEN, "INR", DAY, Map.of(), 0))).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> service.post(new PostCommand(A, "f1", "e", "T", "RIDE", BigDecimal.TEN, "INR", null, Map.of(), 0))).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> service.post(new PostCommand(A, "f1", "e", "T", "RIDE", BigDecimal.ZERO, "INR", DAY, Map.of(), 0))).isInstanceOf(FranchiseException.class);
        assertThat(service.post(new PostCommand(A, "f1", "e-null-refs", "T", "RIDE", BigDecimal.TEN, "INR", DAY, null, 0)).entries()).isNotEmpty();
    }

    private static CommissionPlan companyRunPlan(String id, String tenant) {
        // a company-run ride plan: the platform keeps 15 %, the driver (PROVIDER) gets the rest; no GST
        return new CommissionPlan(id, tenant, "BIKE_TAXI", 1, LocalDate.parse("2026-01-01"), null, BigDecimal.ZERO, false,
                RoundingMode.HALF_UP, CommissionParty.PROVIDER, List.of(new PlanLine(CommissionParty.PLATFORM, 1500),
                        new PlanLine(CommissionParty.PROVIDER, 8500)));
    }

    private PostCommand companyRunSale(String tenant, String vertical, String event) {
        return new PostCommand(tenant, null, event, "RIDE_COMPLETED", vertical, new BigDecimal("200.00"), "INR", DAY,
                Map.of(CommissionParty.PROVIDER, "driver-7"), 0);
    }

    @Test
    void aCompanyRunSaleIsBookedWithNoFranchiseUnderTheOrganizationsPlan() {
        plans.save(companyRunPlan("plan-direct", A));

        Posting posting = service.post(companyRunSale(A, "BIKE_TAXI", "ride-completed:r1"));

        assertThat(posting.duplicate()).isFalse();
        List<LedgerEntry> stored = ledger.entriesOfEvent(A, "ride-completed:r1");
        assertThat(stored).allSatisfy(e -> {
            assertThat(e.franchiseId()).isNull();
            assertThat(e.operatorType()).isEqualTo(com.railcab.franchise.domain.commission.SaleOperatorType.ORGANIZATION);
            assertThat(e.planId()).isEqualTo("plan-direct");
        });
        assertThat(stored).extracting(LedgerEntry::party).containsExactlyInAnyOrder(CommissionParty.PLATFORM, CommissionParty.PROVIDER);
        assertThat(stored.stream().filter(e -> e.party() == CommissionParty.PROVIDER).findFirst().orElseThrow())
                .satisfies(e -> {
                    assertThat(e.partyRef()).isEqualTo("driver-7");
                    assertThat(e.amount()).isEqualByComparingTo("170.00");
                });
        assertThat(db.jdbc().queryForObject("select count(*) from ledger_entry where event_id = 'ride-completed:r1' and operator_type = 'ORGANIZATION'",
                Map.of(), Integer.class)).isEqualTo(2);

        assertThat(service.post(companyRunSale(A, "BIKE_TAXI", "ride-completed:r1")).duplicate()).isTrue();
        assertThat(ledger.entriesOfEvent(B, "ride-completed:r1")).isEmpty();
    }

    @Test
    void aFranchisePlanThatSharesToAnOwnerIsNeverAppliedToACompanyRunSale() {
        // RIDE's plan (setUp) gives the OWNER a share and the remainder
        assertThatThrownBy(() -> service.post(companyRunSale(A, "RIDE", "ride-completed:r2")))
                .isInstanceOf(FranchiseException.class).hasMessageContaining("company-run");
        assertThat(ledger.entriesOfEvent(A, "ride-completed:r2")).isEmpty();
    }

    @Test
    void aCompanyRunSaleOfAnotherOrganizationUsesItsOwnPlanOnly() {
        plans.save(companyRunPlan("plan-direct-a", A));

        assertThatThrownBy(() -> service.post(companyRunSale(B, "BIKE_TAXI", "ride-completed:r3")))
                .isInstanceOf(FranchiseException.class);
        assertThat(ledger.entriesOfEvent(B, "ride-completed:r3")).isEmpty();
    }

    @Test
    void theDatabaseRefusesAFranchiseSaleWithoutAFranchise() {
        assertThatThrownBy(() -> db.jdbc().update("""
                insert into ledger_entry (id, tenant_id, franchise_id, operator_type, event_id, event_type, party, party_ref, amount, currency,
                                          plan_id, plan_version, posted_at)
                values ('x', 'org-a', null, 'FRANCHISE', 'e', 't', 'PLATFORM', 'PLATFORM', 1, 'INR', 'p', 1, now())""", Map.of()))
                .isInstanceOf(DataAccessException.class);
    }
}
