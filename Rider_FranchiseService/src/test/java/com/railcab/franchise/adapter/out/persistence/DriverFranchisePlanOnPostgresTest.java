package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.franchise.application.CommissionPlanService;
import com.railcab.franchise.application.CommissionPlanUseCase;
import com.railcab.franchise.application.PostingFranchiseService;
import com.railcab.franchise.application.RuleResolver;
import com.railcab.franchise.application.SaleSplitService;
import com.railcab.franchise.application.SaleSplitUseCase.SaleQuery;
import com.railcab.franchise.application.SaleSplitUseCase.Split;
import com.railcab.franchise.domain.audit.AuditRecorder;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.CommissionPlan.PlanLine;
import com.railcab.franchise.domain.fee.GstTreatment;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.support.PostgresTestDatabase;
import com.railcab.franchise.support.TestSettings;

/**
 * D9 on a real PostgreSQL: the driver's franchise is read from an active DRIVER membership of an active franchise of the same
 * organization and application, and the sale split uses that franchise's plan instead of the pickup franchise's.
 */
class DriverFranchisePlanOnPostgresTest {

    private static final String A = "org-a";
    private static final String B = "org-b";
    private static final String RIDE = "BESTRIDE_RIDER_APP";
    private static final LocalDate TODAY = LocalDate.parse("2026-10-31");

    private PostgresTestDatabase db;
    private JdbcProviderFranchiseStore store;
    private CommissionPlanService plans;
    private SaleSplitService splits;
    private int members;

    @BeforeEach
    void setUp() {
        db = PostgresTestDatabase.fresh();
        var clock = PostgresTestDatabase.CLOCK;
        JdbcFranchiseStore franchiseStore = new JdbcFranchiseStore(db.jdbc(), clock);
        JdbcCommissionPlanStore planStore = new JdbcCommissionPlanStore(db.jdbc(), db.transaction(), clock);
        plans = new CommissionPlanService(planStore, franchiseStore, TestSettings.core(), mock(AuditRecorder.class), clock);
        RuleResolver resolver = new RuleResolver(new JdbcFeeScheduleStore(db.jdbc(), db.transaction(), clock), planStore,
                new JdbcReferralPlanStore(db.jdbc(), db.transaction(), clock), new JdbcPayoutRuleStore(db.jdbc(), db.transaction(), clock));
        store = new JdbcProviderFranchiseStore(db.jdbc());
        splits = new SaleSplitService(resolver, new PostingFranchiseService(store));
        franchiseStore.insert(A, "pickup-f", "RBM-00001", "owner-pickup");
        franchiseStore.insert(A, "driver-f", "RBM-00002", "owner-driver");
        franchiseStore.insert(B, "other-f", "RBM-00003", "owner-other");
    }

    private void member(String tenant, String franchise, String user, String type, String app, String status) {
        members++;
        db.jdbc().update("""
                insert into franchise_member (id, tenant_id, franchise_id, user_id, member_type, application_code, status, name, email, onboarded_at)
                values (:id, :t, :f, :u, :type, :app, :status, 'Driver', :email, timestamp '2026-10-01 10:00:00' + make_interval(mins => :n))""",
                Map.of("id", "m" + members, "t", tenant, "f", franchise, "u", user, "type", type, "app", app, "status", status,
                        "email", "d" + members + "@example.test", "n", members));
    }

    private void plan(RuleScope scope, int platformBp) {
        plans.create(A, "admin-1", new CommissionPlanUseCase.Command(scope, TODAY, null, GstTreatment.NOT_APPLICABLE, null, null,
                CommissionParty.PROVIDER, null, null, null, null,
                List.of(new PlanLine(CommissionParty.PLATFORM, platformBp), new PlanLine(CommissionParty.PROVIDER, 10000 - platformBp)), null));
    }

    @Test
    void anActiveDriverMembershipNamesTheDriversFranchise() {
        member(A, "driver-f", "driver-1", "DRIVER", RIDE, "ACTIVE");

        assertThat(store.activeDriverFranchise(A, "driver-1", "bestride_rider_app")).contains("driver-f");
        assertThat(store.activeDriverFranchise(A, "driver-2", RIDE)).isEmpty();
        assertThat(store.activeDriverFranchise(A, " ", RIDE)).isEmpty();
        assertThat(store.activeDriverFranchise(A, "driver-1", null)).isEmpty();
    }

    @Test
    void anAgentARemovedDriverAnotherApplicationAndASuspendedFranchiseDoNotCount() {
        member(A, "driver-f", "agent-1", "AGENT", RIDE, "ACTIVE");
        member(A, "driver-f", "gone-1", "DRIVER", RIDE, "REMOVED");
        member(A, "driver-f", "food-1", "DRIVER", "FOOD_DELIVER_APP", "ACTIVE");
        member(A, "pickup-f", "suspended-1", "DRIVER", RIDE, "ACTIVE");
        db.jdbc().getJdbcTemplate().update("update franchise set status = 'SUSPENDED' where id = 'pickup-f'");

        assertThat(store.activeDriverFranchise(A, "agent-1", RIDE)).isEmpty();
        assertThat(store.activeDriverFranchise(A, "gone-1", RIDE)).isEmpty();
        assertThat(store.activeDriverFranchise(A, "food-1", RIDE)).isEmpty();
        assertThat(store.activeDriverFranchise(A, "suspended-1", RIDE)).isEmpty();
    }

    @Test
    void anotherOrganizationsMembershipIsInvisible() {
        member(B, "other-f", "driver-1", "DRIVER", RIDE, "ACTIVE");

        assertThat(store.activeDriverFranchise(A, "driver-1", RIDE)).isEmpty();
        assertThat(store.activeDriverFranchise(B, "driver-1", RIDE)).contains("other-f");
    }

    @Test
    void theSplitUsesTheDriversFranchisePlanNotThePickupFranchisesPlan() {
        plan(RuleScope.ofFranchise("pickup-f", RIDE), 2000);
        plan(RuleScope.ofFranchise("driver-f", RIDE), 0);
        plan(RuleScope.platform(), 1000);
        member(A, "driver-f", "driver-1", "DRIVER", RIDE, "ACTIVE");

        Split driverRide = splits.split(new SaleQuery(A, "pickup-f", RIDE, "VJW", new BigDecimal("100.00"), TODAY, "RIDE_COMPLETED", "driver-1"));
        Split otherDriver = splits.split(new SaleQuery(A, "pickup-f", RIDE, "VJW", new BigDecimal("100.00"), TODAY, "RIDE_COMPLETED", "driver-9"));
        Split companyRun = splits.split(new SaleQuery(A, null, RIDE, "VJW", new BigDecimal("100.00"), TODAY, "RIDE_COMPLETED", "driver-9"));

        assertThat(driverRide.franchiseId()).isEqualTo("driver-f");
        assertThat(driverRide.providerShare()).isEqualByComparingTo("100.00");
        assertThat(otherDriver.franchiseId()).isEqualTo("pickup-f");
        assertThat(otherDriver.platformFee()).isEqualByComparingTo("20.00");
        assertThat(companyRun.franchiseId()).isNull();
        assertThat(companyRun.platformFee()).isEqualByComparingTo("10.00");
    }
}
