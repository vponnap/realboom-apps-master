package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.franchise.application.CommissionPlanService;
import com.railcab.franchise.application.CommissionPlanUseCase;
import com.railcab.franchise.application.DefaultCommissionPlansService;
import com.railcab.franchise.application.DefaultCommissionPlansUseCase.Command;
import com.railcab.franchise.application.DefaultCommissionPlansUseCase.Outcome;
import com.railcab.franchise.application.DefaultCommissionPlansUseCase.Result;
import com.railcab.franchise.application.EventTypeService;
import com.railcab.franchise.application.RuleResolver;
import com.railcab.franchise.application.SaleSplitService;
import com.railcab.franchise.application.SaleSplitUseCase.SaleQuery;
import com.railcab.franchise.application.SaleSplitUseCase.Split;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.audit.AuditRecorder;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.CommissionPlan.PlanLine;
import com.railcab.franchise.domain.fee.GstTreatment;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.support.PostgresTestDatabase;
import com.railcab.franchise.support.TestSettings;

/**
 * "Apply default plans" on a real PostgreSQL: the company-run subscription and ride plans and, per franchise of the ride app, the ride and
 * subscription plans; a repeat creates nothing; an admin's own franchise ride plan is kept; another organization gets nothing.
 */
class DefaultCommissionPlansOnPostgresTest {

    private static final String A = "org-a";
    private static final String B = "org-b";
    private static final String RIDE = "BESTRIDE_RIDER_APP";
    private static final LocalDate TODAY = PostgresTestDatabase.NOW.atZone(java.time.ZoneOffset.UTC).toLocalDate();

    private PostgresTestDatabase db;
    private JdbcCommissionPlanStore planStore;
    private CommissionPlanService plans;
    private DefaultCommissionPlansService defaults;
    private SaleSplitService splits;

    @BeforeEach
    void setUp() {
        db = PostgresTestDatabase.fresh();
        var clock = PostgresTestDatabase.CLOCK;
        JdbcFranchiseStore franchiseStore = new JdbcFranchiseStore(db.jdbc(), clock);
        planStore = new JdbcCommissionPlanStore(db.jdbc(), db.transaction(), clock);
        EventTypeService catalog = new EventTypeService(new JdbcEventTypeStore(db.jdbc()), mock(AuditRecorder.class), clock);
        plans = new CommissionPlanService(planStore, franchiseStore, TestSettings.core(), mock(AuditRecorder.class), clock, catalog);
        defaults = new DefaultCommissionPlansService(plans, planStore, franchiseStore, clock);
        splits = new SaleSplitService(new RuleResolver(new JdbcFeeScheduleStore(db.jdbc(), db.transaction(), clock), planStore,
                new JdbcReferralPlanStore(db.jdbc(), db.transaction(), clock), new JdbcPayoutRuleStore(db.jdbc(), db.transaction(), clock)));
        franchiseStore.insert(A, "f1", "RBM-00001", "owner-1");
        franchiseStore.insert(A, "f2", "RBM-00002", "owner-2");
        franchiseStore.insert(A, "food", "RBM-00003", "owner-3");
        franchiseStore.insert(B, "fb", "RBM-00004", "owner-4");
        application("f1", RIDE);
        application("f2", RIDE);
        application("food", "FOOD_DELIVER_APP");
        application("fb", RIDE);
    }

    private void application(String franchise, String app) {
        db.jdbc().getJdbcTemplate().update("""
                insert into franchise_application (id, tenant_id, franchise_id, application_code, agent_limit, fee, currency, created_at)
                select ?, tenant_id, id, ?, 5, 0, 'INR', now() from franchise where id = ?""", "app-" + franchise, app, franchise);
    }

    private Split split(String franchise, String event) {
        return splits.split(new SaleQuery(A, franchise, RIDE, null, new BigDecimal("100.00"), TODAY, event));
    }

    @Test
    void createsTheCompanyRunSubscriptionPlanAndARideAndASubscriptionPlanPerRideFranchise() {
        List<Result> results = defaults.apply(A, "admin-1", null);

        assertThat(results).hasSize(6).allSatisfy(r -> assertThat(r.outcome()).isEqualTo(Outcome.CREATED));
        assertThat(results).extracting(Result::scope).containsExactlyInAnyOrder(
                RuleScope.ofEventType("DRIVER_SUBSCRIPTION", RIDE),
                RuleScope.ofEventType("RIDE_COMPLETED", RIDE),
                RuleScope.ofFranchise("f1", RIDE).withEventType("RIDE_COMPLETED"),
                RuleScope.ofFranchise("f1", RIDE).withEventType("DRIVER_SUBSCRIPTION"),
                RuleScope.ofFranchise("f2", RIDE).withEventType("RIDE_COMPLETED"),
                RuleScope.ofFranchise("f2", RIDE).withEventType("DRIVER_SUBSCRIPTION"));
        assertThat(split("f1", "RIDE_COMPLETED").providerShare()).isEqualByComparingTo("100.00");
        Split subscription = split("f1", "DRIVER_SUBSCRIPTION");
        assertThat(subscription.platformFee()).isEqualByComparingTo("50.00");
        assertThat(subscription.shares()).anySatisfy(s -> {
            assertThat(s.party()).isEqualTo(CommissionParty.OWNER);
            assertThat(s.amount()).isEqualByComparingTo("50.00");
        });
        assertThat(split(null, "DRIVER_SUBSCRIPTION").platformFee()).isEqualByComparingTo("100.00");
        assertThat(split(null, "RIDE_COMPLETED").providerShare()).isEqualByComparingTo("100.00");
    }

    @Test
    void aRepeatCreatesNothingAndANewFranchiseGetsItsPlans() {
        defaults.apply(A, "admin-1", null);
        db.jdbc().getJdbcTemplate().update("insert into franchise (id, tenant_id, code, owner_user_id, status, version, created_at, updated_at,"
                + " onboarding_status) select 'f3', tenant_id, 'RBM-00009', 'owner-9', status, 0, created_at, updated_at, onboarding_status"
                + " from franchise where id = 'f1'");
        application("f3", RIDE);

        List<Result> again = defaults.apply(A, "admin-1", null);

        assertThat(again).filteredOn(r -> r.outcome() == Outcome.CREATED).extracting(r -> r.scope().franchiseId()).containsOnly("f3").hasSize(2);
        assertThat(again).filteredOn(r -> r.outcome() == Outcome.EXISTING).hasSize(6).allSatisfy(r -> assertThat(r.planId()).isNull());
    }

    @Test
    void aFranchisesOwnRidePlanIsKeptAndTheValuesGivenAreUsed() {
        plans.create(A, "admin-1", new CommissionPlanUseCase.Command(RuleScope.ofFranchise("f1", RIDE), TODAY, null, GstTreatment.NOT_APPLICABLE,
                null, null, CommissionParty.PROVIDER, null, null, null, null,
                List.of(new PlanLine(CommissionParty.PLATFORM, 2000), new PlanLine(CommissionParty.PROVIDER, 8000)), null));

        List<Result> results = defaults.apply(A, "admin-1", new Command(TODAY, 9000, 3000));

        assertThat(results).filteredOn(r -> r.scope().equals(RuleScope.ofFranchise("f1", RIDE).withEventType("RIDE_COMPLETED")))
                .singleElement().satisfies(r -> assertThat(r.outcome()).isEqualTo(Outcome.EXISTING));
        assertThat(split("f1", "RIDE_COMPLETED").platformFee()).isEqualByComparingTo("20.00");
        assertThat(split("f2", "RIDE_COMPLETED").platformFee()).isEqualByComparingTo("10.00");
        assertThat(split("f2", "DRIVER_SUBSCRIPTION").platformFee()).isEqualByComparingTo("70.00");
        assertThat(split(null, "RIDE_COMPLETED").platformFee()).isEqualByComparingTo("10.00");
    }

    @Test
    void anotherOrganizationGetsNothingAndABadShareIsRefused() {
        defaults.apply(A, "admin-1", null);

        assertThat(planStore.exists(B, RuleScope.ofEventType("DRIVER_SUBSCRIPTION", RIDE))).isFalse();
        assertThat(planStore.exists(B, RuleScope.ofEventType("RIDE_COMPLETED", RIDE))).isFalse();
        assertThat(planStore.exists(B, RuleScope.ofFranchise("fb", RIDE).withEventType("RIDE_COMPLETED"))).isFalse();
        assertThatThrownBy(() -> defaults.apply(A, "admin-1", new Command(null, 10001, null))).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> defaults.apply(A, "admin-1", new Command(null, null, -1))).isInstanceOf(FranchiseException.class);
    }

    @Test
    void anOrganizationWideRideAppPlanIsKeptForDriversWithoutAFranchise() {
        plans.create(A, "admin-1", new CommissionPlanUseCase.Command(RuleScope.ofVertical(RIDE), TODAY, null, GstTreatment.NOT_APPLICABLE,
                null, null, CommissionParty.PROVIDER, null, null, null, null,
                List.of(new PlanLine(CommissionParty.PLATFORM, 1500), new PlanLine(CommissionParty.PROVIDER, 8500)), null));

        List<Result> results = defaults.apply(A, "admin-1", null);

        assertThat(results).filteredOn(r -> r.scope().equals(RuleScope.ofEventType("RIDE_COMPLETED", RIDE)))
                .singleElement().satisfies(r -> assertThat(r.outcome()).isEqualTo(Outcome.EXISTING));
        assertThat(planStore.exists(A, RuleScope.ofEventType("RIDE_COMPLETED", RIDE))).isFalse();
        assertThat(split(null, "RIDE_COMPLETED").platformFee()).isEqualByComparingTo("15.00");
    }
}
