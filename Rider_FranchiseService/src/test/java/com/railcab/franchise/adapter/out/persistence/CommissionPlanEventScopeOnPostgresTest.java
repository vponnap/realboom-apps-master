package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import com.railcab.franchise.application.CommissionPlanService;
import com.railcab.franchise.application.CommissionPlanUseCase;
import com.railcab.franchise.application.EventTypeService;
import com.railcab.franchise.application.RuleResolver;
import com.railcab.franchise.application.SaleSplitService;
import com.railcab.franchise.application.SaleSplitUseCase.SaleQuery;
import com.railcab.franchise.application.SaleSplitUseCase.Split;
import com.railcab.franchise.domain.audit.AuditRecorder;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.CommissionPlan.PlanLine;
import com.railcab.franchise.domain.eventtype.UnknownEventTypeException;
import com.railcab.franchise.domain.fee.GstTreatment;
import com.railcab.franchise.domain.named.PlanLinks;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.domain.rule.ScopeLevel;
import com.railcab.franchise.support.PostgresTestDatabase;
import com.railcab.franchise.support.TestSettings;

/**
 * Commission plans per event type at every scope (V31) on a real PostgreSQL: a franchise, a linked named plan and a city each keep a plan
 * per event next to their plan for every event, the event row wins inside its level, the levels keep their order, the database refuses an
 * event type on a VERTICAL row, the shared catalog knows DRIVER_SUBSCRIPTION, and another organization's plans never apply.
 */
class CommissionPlanEventScopeOnPostgresTest {

    private static final String A = "org-a";
    private static final String B = "org-b";
    private static final String RIDE = "BESTRIDE_RIDER_APP";
    private static final String RIDE_EVENT = "RIDE_COMPLETED";
    private static final String SUB = "DRIVER_SUBSCRIPTION";
    private static final LocalDate TODAY = LocalDate.parse("2026-10-31");

    private PostgresTestDatabase db;
    private CommissionPlanService plans;
    private SaleSplitService splits;
    private JdbcPlanLinkStore links;

    @BeforeEach
    void setUp() {
        db = PostgresTestDatabase.fresh();
        var clock = PostgresTestDatabase.CLOCK;
        JdbcFranchiseStore franchiseStore = new JdbcFranchiseStore(db.jdbc(), clock);
        JdbcCommissionPlanStore planStore = new JdbcCommissionPlanStore(db.jdbc(), db.transaction(), clock);
        EventTypeService catalog = new EventTypeService(new JdbcEventTypeStore(db.jdbc()), mock(AuditRecorder.class), clock);
        plans = new CommissionPlanService(planStore, franchiseStore, TestSettings.core(), mock(AuditRecorder.class), clock, catalog);
        links = new JdbcPlanLinkStore(db.jdbc(), clock);
        RuleResolver resolver = new RuleResolver(new JdbcFeeScheduleStore(db.jdbc(), db.transaction(), clock), planStore,
                new JdbcReferralPlanStore(db.jdbc(), db.transaction(), clock), new JdbcPayoutRuleStore(db.jdbc(), db.transaction(), clock), links);
        splits = new SaleSplitService(resolver);
        franchiseStore.insert(A, "f1", "RBM-00001", "owner-1");
        franchiseStore.insert(A, "f2", "RBM-00002", "owner-2");
    }

    /** A plan giving {@code platformBp} to the platform and the rest to the party named. */
    private void plan(String tenant, RuleScope scope, int platformBp, CommissionParty rest) {
        plans.create(tenant, "admin-1", new CommissionPlanUseCase.Command(scope, TODAY, null, GstTreatment.NOT_APPLICABLE, null, null,
                rest, null, null, null, null, List.of(new PlanLine(CommissionParty.PLATFORM, platformBp), new PlanLine(rest, 10000 - platformBp)), null));
    }

    private Split split(String tenant, String franchiseId, String city, String eventType) {
        return splits.split(new SaleQuery(tenant, franchiseId, RIDE, city, new BigDecimal("100.00"), TODAY, eventType));
    }

    @Test
    void aFranchiseHasARidePlanAndASubscriptionPlanSideBySide() {
        plan(A, RuleScope.ofFranchise("f1", RIDE), 0, CommissionParty.PROVIDER);
        plan(A, RuleScope.ofFranchise("f1", RIDE).withEventType(SUB), 5000, CommissionParty.OWNER);

        Split ride = split(A, "f1", null, RIDE_EVENT);
        Split subscription = split(A, "f1", null, SUB);

        assertThat(ride.scopeLevel()).isEqualTo(ScopeLevel.FRANCHISE);
        assertThat(ride.providerShare()).isEqualByComparingTo("100.00");
        assertThat(subscription.scopeLevel()).isEqualTo(ScopeLevel.FRANCHISE);
        assertThat(subscription.platformFee()).isEqualByComparingTo("50.00");
        assertThat(subscription.shares()).anySatisfy(s -> {
            assertThat(s.party()).isEqualTo(CommissionParty.OWNER);
            assertThat(s.amount()).isEqualByComparingTo("50.00");
        });
    }

    @Test
    void anEventPlanOfALowerLevelNeverBeatsAHigherLevelsPlanWithoutEvent() {
        plan(A, RuleScope.ofFranchise("f1", RIDE), 1000, CommissionParty.PROVIDER);
        plan(A, RuleScope.ofCity("VJW", RIDE).withEventType(SUB), 5000, CommissionParty.PROVIDER);
        plan(A, RuleScope.ofEventType(SUB, RIDE), 9000, CommissionParty.PROVIDER);

        assertThat(split(A, "f1", "VJW", SUB).platformFee()).isEqualByComparingTo("10.00");
        // without a franchise the city's event row wins over the vertical's event plan
        assertThat(split(A, null, "VJW", SUB).platformFee()).isEqualByComparingTo("50.00");
        assertThat(split(A, null, "HYD", SUB).platformFee()).isEqualByComparingTo("90.00");
    }

    @Test
    void aCitysEventRowAppliesOnlyToThatEvent() {
        plan(A, RuleScope.ofCity("VJW", RIDE), 1000, CommissionParty.PROVIDER);
        plan(A, RuleScope.ofCity("VJW", RIDE).withEventType(SUB), 3000, CommissionParty.PROVIDER);

        assertThat(split(A, null, "VJW", SUB).platformFee()).isEqualByComparingTo("30.00");
        assertThat(split(A, null, "VJW", RIDE_EVENT).platformFee()).isEqualByComparingTo("10.00");
        assertThat(split(A, null, "VJW", null).platformFee()).isEqualByComparingTo("10.00");
    }

    @Test
    void aLinkedNamedPlansEventRowWinsOverTheSameNamedPlanWithoutOne() {
        plan(A, RuleScope.ofPlan("GOLD", RIDE), 1000, CommissionParty.PROVIDER);
        plan(A, RuleScope.ofPlan("GOLD", RIDE).withEventType(SUB), 4000, CommissionParty.OWNER);
        links.link(A, "f2", RIDE, new PlanLinks(null, "GOLD", null), "admin-1");

        Split subscription = split(A, "f2", null, SUB);
        assertThat(subscription.scopeLevel()).isEqualTo(ScopeLevel.PLAN);
        assertThat(subscription.platformFee()).isEqualByComparingTo("40.00");
        assertThat(split(A, "f2", null, RIDE_EVENT).platformFee()).isEqualByComparingTo("10.00");
    }

    @Test
    void theEventTypeMustBeInTheCatalogAtEveryLevel() {
        assertThatThrownBy(() -> plan(A, RuleScope.ofFranchise("f1", RIDE).withEventType("TELEPORTED"), 1000, CommissionParty.PROVIDER))
                .isInstanceOf(UnknownEventTypeException.class);
    }

    @Test
    void theDatabaseRefusesAnEventTypeOnAVerticalRowAndSeedsTheSubscriptionEvent() {
        assertThatThrownBy(() -> db.jdbc().getJdbcTemplate().update("""
                insert into commission_plan (id, tenant_id, scope_level, franchise_id, city_code, vertical, place_type, country_code, plan_code,
                    event_type, plan_version, effective_from, gst_treatment, rounding_mode, remainder_party, cashback_condition,
                    unearned_cashback_party, version, created_at, updated_at)
                values ('x', 'org-a', 'VERTICAL', '', '', 'BESTRIDE_RIDER_APP', '', '', '', 'DRIVER_SUBSCRIPTION', 1, date '2026-10-31',
                    'NOT_APPLICABLE', 'HALF_UP', 'PLATFORM', 'ALWAYS', 'PLATFORM', 0, now(), now())"""))
                .isInstanceOf(DataIntegrityViolationException.class);
        Boolean locationBased = db.jdbc().getJdbcTemplate().queryForObject(
                "select location_based from event_type where tenant_id is null and code = 'DRIVER_SUBSCRIPTION' and application_code = 'BESTRIDE_RIDER_APP'",
                Boolean.class);
        assertThat(locationBased).isFalse();
    }

    @Test
    void anotherOrganizationsEventPlanNeverApplies() {
        plan(A, RuleScope.ofEventType(SUB, RIDE), 5000, CommissionParty.PROVIDER);
        plan(B, RuleScope.platform(), 1000, CommissionParty.PROVIDER);

        assertThat(split(B, null, null, SUB).scopeLevel()).isEqualTo(ScopeLevel.PLATFORM);
        assertThat(split(B, null, null, SUB).platformFee()).isEqualByComparingTo("10.00");
    }
}
