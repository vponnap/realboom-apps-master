package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.CommissionPlan;
import com.railcab.franchise.domain.fee.FeeSchedule;
import com.railcab.franchise.domain.fee.GstTreatment;
import com.railcab.franchise.domain.named.NamedPlan;
import com.railcab.franchise.domain.named.NamedPlanKind;
import com.railcab.franchise.domain.packages.PackageTemplate;
import com.railcab.franchise.domain.packages.PackageTemplateStore;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.support.PostgresTestDatabase;

/**
 * The optional example SQL loads cleanly, is labelled as an example, creates named fee and commission plans of the spec figures that
 * follow the commission-plan rules, and four packages that pick them.
 */
class ExamplePackageTemplatesScriptTest {
    private static final LocalDate FROM = LocalDate.parse("2026-11-01");

    private PostgresTestDatabase db;
    private JdbcPackageTemplateStore store;
    private JdbcNamedPlanStore names;
    private JdbcCommissionPlanStore plans;
    private JdbcFeeScheduleStore fees;

    @BeforeEach
    void setUp() {
        db = PostgresTestDatabase.fresh();
        store = new JdbcPackageTemplateStore(db.jdbc(), PostgresTestDatabase.CLOCK);
        names = new JdbcNamedPlanStore(db.jdbc(), PostgresTestDatabase.CLOCK);
        plans = new JdbcCommissionPlanStore(db.jdbc(), db.transaction(), PostgresTestDatabase.CLOCK);
        fees = new JdbcFeeScheduleStore(db.jdbc(), db.transaction(), PostgresTestDatabase.CLOCK);
    }

    private void load(String tenant) throws Exception {
        String script = Files.readString(Path.of("ops", "example-package-templates.sql")).replace(":'tenant'", "'" + tenant + "'")
                .replace(":'from'", "'" + FROM + "'");
        try (var connection = db.dataSource().getConnection(); var statement = connection.createStatement()) {
            statement.execute(script);
        }
    }

    @Test
    void theExamplePlansAndPackagesLoadAreLabelledAndFollowTheSpecFigures() throws Exception {
        assertThat(store.list("org-a", null, new Paging.Query(0, 20)).items()).as("a fresh environment is empty").isEmpty();

        load("org-a");

        assertThat(names.list("org-a", NamedPlanKind.FEE_SCHEDULE, null)).extracting(NamedPlan::name)
                .containsExactly("EXAMPLE - Matrimony fee", "EXAMPLE - Ride fee");
        List<NamedPlan> commission = names.list("org-a", NamedPlanKind.COMMISSION_PLAN, null);
        assertThat(commission).hasSize(4).allSatisfy(plan -> assertThat(plan.name()).startsWith("EXAMPLE - "));
        // every named commission plan is a valid plan: lines add to 10000 with OWNER the remainder (the store rebuilds it through the same rules)
        Map<String, Map<CommissionParty, Integer>> lines = commission.stream().collect(Collectors.toMap(NamedPlan::planCode, plan -> {
            CommissionPlan rule = plans.findEffective("org-a", RuleScope.ofPlan(plan.planCode(), plan.applicationCode()), FROM).orElseThrow();
            assertThat(rule.remainderParty()).isEqualTo(CommissionParty.OWNER);
            return rule.lines().stream().collect(Collectors.toMap(l -> l.party(), l -> l.basisPoints()));
        }));
        assertThat(lines.get("EXAMPLE_MATRIMONY_AGENT_10")).containsEntry(CommissionParty.AGENT, 1000).containsEntry(CommissionParty.OWNER, 8000);
        assertThat(lines.get("EXAMPLE_MATRIMONY_AGENT_15")).containsEntry(CommissionParty.AGENT, 1500).containsEntry(CommissionParty.OWNER, 7500);
        assertThat(lines.get("EXAMPLE_MATRIMONY_AGENT_20")).containsEntry(CommissionParty.AGENT, 2000).containsEntry(CommissionParty.OWNER, 7000);
        assertThat(lines.get("EXAMPLE_RIDE_COMMISSION")).containsEntry(CommissionParty.MEMBER_CASHBACK, 5000).containsEntry(CommissionParty.CUSTOMER_POOL, 500)
                .containsEntry(CommissionParty.PLATFORM, 1000).containsEntry(CommissionParty.OWNER, 3500);
        FeeSchedule fee = fees.findEffective("org-a", RuleScope.ofPlan("EXAMPLE_MATRIMONY_FEE", "MATRIMONY"), FROM).orElseThrow();
        assertThat(fee.terms().fixedAmount()).isEqualByComparingTo("100000");
        assertThat(fee.terms().gstTreatment()).isEqualTo(GstTreatment.INCLUSIVE);
        assertThat(fee.maxAgents()).as("a package has no agent places of its own: its fee plan gives them").isEqualTo(20);

        List<PackageTemplate> packages = store.list("org-a", new PackageTemplateStore.Filter(null, null, null), new Paging.Query(0, 20)).items();
        assertThat(packages).hasSize(4).allSatisfy(t -> {
            assertThat(t.name()).startsWith("EXAMPLE - ");
            assertThat(t.description()).contains("EXAMPLE to be confirmed by the owner");
            assertThat(t.active()).isTrue();
            assertThat(t.plans().feePlanCode()).isNotNull();
            assertThat(t.plans().commissionPlanCode()).isNotNull();
            assertThat(t.plans().referralPlanCode()).as("referral 0: no referral plan").isNull();
            assertThat(names.find("org-a", NamedPlanKind.COMMISSION_PLAN, t.plans().commissionPlanCode()).orElseThrow().applicationCode())
                    .isEqualTo(t.applicationCode());
        });
        assertThat(store.list("org-b", null, new Paging.Query(0, 20)).items()).as("only the named organization gets them").isEmpty();
        assertThat(names.list("org-b", NamedPlanKind.COMMISSION_PLAN, null)).isEmpty();
    }

    @Test
    void runningItTwiceForTheSameOrganizationStopsOnTheUniqueCode() throws Exception {
        load("org-a");

        org.junit.jupiter.api.Assertions.assertThrows(java.sql.SQLException.class, () -> load("org-a"));
        assertThat(store.list("org-a", null, new Paging.Query(0, 20)).totalElements()).isEqualTo(4);
        load("org-b");
        assertThat(store.list("org-b", null, new Paging.Query(0, 20)).totalElements()).isEqualTo(4);
    }
}
