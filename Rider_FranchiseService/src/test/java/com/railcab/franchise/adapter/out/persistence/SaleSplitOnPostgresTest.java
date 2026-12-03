package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.franchise.domain.audit.AuditRecorder;
import com.railcab.franchise.application.CommissionPlanService;
import com.railcab.franchise.application.CommissionPlanUseCase;
import com.railcab.franchise.application.RuleResolver;
import com.railcab.franchise.application.SaleSplitService;
import com.railcab.franchise.application.SaleSplitUseCase.SaleQuery;
import com.railcab.franchise.application.SaleSplitUseCase.Split;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.CommissionPlan.PlanLine;
import com.railcab.franchise.domain.fee.GstTreatment;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.domain.rule.ScopeLevel;
import com.railcab.franchise.support.PostgresTestDatabase;
import com.railcab.franchise.support.TestSettings;

/**
 * One rule for how a sale is split, on a real PostgreSQL: the organization's platform plan for a company-run sale, a city plan
 * over it, the franchise's own plan for a franchise sale, the provider as the remainder, and nothing from another organization.
 */
class SaleSplitOnPostgresTest {
    private static final String A = "org-a";
    private static final String B = "org-b";
    private static final String RIDE = "BESTRIDE_RIDER_APP";
    private static final LocalDate TODAY = LocalDate.parse("2026-10-31");

    private CommissionPlanService plans;
    private SaleSplitService splits;

    @BeforeEach
    void setUp() {
        PostgresTestDatabase db = PostgresTestDatabase.fresh();
        var clock = PostgresTestDatabase.CLOCK;
        JdbcFranchiseStore franchiseStore = new JdbcFranchiseStore(db.jdbc(), clock);
        JdbcCommissionPlanStore planStore = new JdbcCommissionPlanStore(db.jdbc(), db.transaction(), clock);
        plans = new CommissionPlanService(planStore, franchiseStore, TestSettings.core(), mock(AuditRecorder.class), clock);
        RuleResolver resolver = new RuleResolver(new JdbcFeeScheduleStore(db.jdbc(), db.transaction(), clock), planStore,
                new JdbcReferralPlanStore(db.jdbc(), db.transaction(), clock), new JdbcPayoutRuleStore(db.jdbc(), db.transaction(), clock));
        splits = new SaleSplitService(resolver);
        franchiseStore.insert(A, "f1", "RBM-00001", "owner-1");
    }

    /** Platform takes {@code platformBp} of the base, the provider gets the rest; GST not applicable (a fare, not a fee). */
    private void plan(String tenant, RuleScope scope, int platformBp, PlanLine... extra) {
        List<PlanLine> lines = new java.util.ArrayList<>(List.of(new PlanLine(CommissionParty.PLATFORM, platformBp),
                new PlanLine(CommissionParty.PROVIDER, 10000 - platformBp - java.util.Arrays.stream(extra).mapToInt(PlanLine::basisPoints).sum())));
        lines.addAll(List.of(extra));
        plans.create(tenant, "admin-1", new CommissionPlanUseCase.Command(scope, TODAY, null, GstTreatment.NOT_APPLICABLE, null, null,
                CommissionParty.PROVIDER, null, null, null, null, lines, null));
    }

    private Split split(String tenant, String franchiseId, String city, String gross) {
        return splits.split(new SaleQuery(tenant, franchiseId, RIDE, city, new BigDecimal(gross), TODAY));
    }

    @Test
    void aCompanyRunSaleIsSplitByTheOrganizationsPlatformPlanWithTheProviderAsRemainder() {
        plan(A, RuleScope.platform(), 1000);

        Split split = split(A, null, null, "250.00");

        assertThat(split.scopeLevel()).isEqualTo(ScopeLevel.PLATFORM);
        assertThat(split.platformFee()).isEqualByComparingTo("25.00");
        assertThat(split.providerShare()).isEqualByComparingTo("225.00");
        assertThat(split.gst()).isEqualByComparingTo("0");
        assertThat(split.shares().stream().map(com.railcab.franchise.application.SaleSplitUseCase.Share::amount).reduce(BigDecimal.ZERO, BigDecimal::add)
                .add(split.gst())).isEqualByComparingTo("250.00");
    }

    @Test
    void aCityPlanOverridesThePlatformPlanForThatCity() {
        plan(A, RuleScope.platform(), 1000);
        plan(A, RuleScope.ofCity("VJW", RIDE), 1500);

        assertThat(split(A, null, "VJW", "100.00").platformFee()).isEqualByComparingTo("15.00");
        assertThat(split(A, null, "VJW", "100.00").scopeLevel()).isEqualTo(ScopeLevel.CITY_VERTICAL);
        assertThat(split(A, null, "HYD", "100.00").platformFee()).isEqualByComparingTo("10.00");
    }

    @Test
    void aFranchiseSaleUsesTheFranchisesOwnPlanAndKeepsTheOwnersShare() {
        plan(A, RuleScope.platform(), 1000);
        plan(A, RuleScope.ofFranchise("f1", RIDE), 500, new PlanLine(CommissionParty.OWNER, 1000));

        Split franchised = split(A, "f1", "VJW", "100.00");

        assertThat(franchised.scopeLevel()).isEqualTo(ScopeLevel.FRANCHISE);
        assertThat(franchised.platformFee()).isEqualByComparingTo("5.00");
        assertThat(franchised.providerShare()).isEqualByComparingTo("85.00");
        assertThat(franchised.shares()).anySatisfy(s -> {
            assertThat(s.party()).isEqualTo(CommissionParty.OWNER);
            assertThat(s.amount()).isEqualByComparingTo("10.00");
        });
        // A company-run sale of the same organization is not touched by the franchise's plan.
        assertThat(split(A, null, "VJW", "100.00").platformFee()).isEqualByComparingTo("10.00");
    }

    @Test
    void anotherOrganizationsPlanNeverApplies() {
        plan(A, RuleScope.platform(), 1000);

        assertThatThrownBy(() -> split(B, null, null, "100.00"))
                .isInstanceOf(FranchiseException.class)
                .satisfies(e -> assertThat(((FranchiseException) e).kind()).isEqualTo(FranchiseException.Kind.NOT_FOUND));
    }

    @Test
    void theSaleNeedsAnOrganizationAVerticalADayAndAPositiveAmount() {
        plan(A, RuleScope.platform(), 1000);

        assertThatThrownBy(() -> splits.split(new SaleQuery(" ", null, RIDE, null, BigDecimal.TEN, TODAY))).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> splits.split(new SaleQuery(A, null, null, null, BigDecimal.TEN, TODAY))).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> splits.split(new SaleQuery(A, null, RIDE, null, BigDecimal.TEN, null))).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> split(A, null, null, "0")).isInstanceOf(FranchiseException.class);
    }

}
