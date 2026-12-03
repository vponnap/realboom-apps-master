package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import com.railcab.franchise.support.PostgresTestDatabase;

/** The V3 migration keeps old commission plans meaning what they meant, and the optional example SQL loads cleanly into an empty database. */
class MoneyRulesMigrationAndExampleTest {

    @Test
    void v3TurnsTheOldGstFractionAndFlagIntoBasisPointsAndATreatmentAndPlacesOldPlansInTheVerticalScope() {
        PostgresTestDatabase db = PostgresTestDatabase.fresh();
        Flyway old = Flyway.configure().dataSource(db.dataSource()).locations("classpath:db/migration").cleanDisabled(false).target("2").load();
        old.clean();
        old.migrate();
        JdbcTemplate jdbc = db.jdbc().getJdbcTemplate();
        jdbc.update("insert into commission_plan (id, tenant_id, vertical, plan_version, effective_from, gst_rate, gst_inclusive, rounding_mode, remainder_party, "
                + "created_at, updated_at) values ('p-in', 'org-a', 'RIDE', 1, date '2026-01-01', 0.1800, true, 'HALF_UP', 'OWNER', now(), now())");
        jdbc.update("insert into commission_plan (id, tenant_id, vertical, plan_version, effective_from, gst_rate, gst_inclusive, rounding_mode, remainder_party, "
                + "created_at, updated_at) values ('p-ex', 'org-a', 'FOOD', 1, date '2026-01-01', 0.0500, false, 'HALF_UP', 'OWNER', now(), now())");
        jdbc.update("insert into commission_plan (id, tenant_id, vertical, plan_version, effective_from, gst_rate, gst_inclusive, rounding_mode, remainder_party, "
                + "created_at, updated_at) values ('p-none', 'org-a', 'MATRIMONY', 1, date '2026-01-01', 0.0000, false, 'HALF_UP', 'OWNER', now(), now())");
        jdbc.update("insert into commission_plan_line (plan_id, tenant_id, party, basis_points) values ('p-in', 'org-a', 'OWNER', 10000)");

        Flyway.configure().dataSource(db.dataSource()).locations("classpath:db/migration").load().migrate();

        Map<String, Object> inclusive = jdbc.queryForMap("select * from commission_plan where id = 'p-in'");
        assertThat(inclusive).containsEntry("gst_rate_bp", 1800).containsEntry("gst_treatment", "INCLUSIVE").containsEntry("scope_level", "VERTICAL")
                .containsEntry("franchise_id", "").containsEntry("city_code", "").containsEntry("cashback_condition", "ALWAYS")
                .containsEntry("unearned_cashback_party", "PLATFORM").doesNotContainKeys("gst_rate", "gst_inclusive");
        assertThat(jdbc.queryForMap("select gst_rate_bp, gst_treatment from commission_plan where id = 'p-ex'")).containsEntry("gst_rate_bp", 500)
                .containsEntry("gst_treatment", "EXCLUSIVE");
        Map<String, Object> none = jdbc.queryForMap("select gst_rate_bp, gst_treatment from commission_plan where id = 'p-none'");
        assertThat(none.get("gst_rate_bp")).isNull();
        assertThat(none).containsEntry("gst_treatment", "NOT_APPLICABLE");
        assertThat(jdbc.queryForMap("select value_type, active, fixed_amount from commission_plan_line where plan_id = 'p-in'")).containsEntry("value_type", "PERCENTAGE")
                .containsEntry("active", true);
    }

    @Test
    void theExampleSqlLoadsTheSpecDefaultsAndTheRidePlanSharesRs100AsTheSpecSays() throws Exception {
        PostgresTestDatabase db = PostgresTestDatabase.fresh();
        String script = Files.readString(Path.of("ops", "example-money-rules.sql")).replace(":'tenant'", "'org-a'").replace(":'from'", "'2026-11-01'");
        JdbcTemplate jdbc = db.jdbc().getJdbcTemplate();

        assertThat(jdbc.queryForObject("select count(*) from commission_plan", Long.class)).isZero();
        jdbc.execute(script);

        assertThat(jdbc.queryForObject("select count(*) from commission_plan", Long.class)).isEqualTo(3);
        assertThat(jdbc.queryForObject("select count(*) from commission_plan_line where tenant_id = 'org-a'", Long.class)).isEqualTo(5 + 5 + 4);
        assertThat(jdbc.queryForMap("select fee_amount, gst_rate_bp, max_agents from franchise_fee_schedule")).containsEntry("gst_rate_bp", 1800)
                .containsEntry("max_agents", 20);
        assertThat(jdbc.queryForObject("select count(*) from referral_plan", Long.class)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from payout_rule", Long.class)).isZero();

        var plans = new JdbcCommissionPlanStore(db.jdbc(), db.transaction(), PostgresTestDatabase.CLOCK);
        var ride = plans.findEffective("org-a", "RIDE", LocalDate.parse("2026-11-01")).orElseThrow();
        var breakdown = com.railcab.franchise.domain.commission.CommissionCalculator.calculate(ride, new BigDecimal("100"), false, 0);
        assertThat(breakdown.base()).isEqualByComparingTo("84.75");
        assertThat(breakdown.amountOf(com.railcab.franchise.domain.commission.CommissionParty.OWNER)).isEqualByComparingTo("29.65");
        assertThat(breakdown.amountOf(com.railcab.franchise.domain.commission.CommissionParty.MEMBER_CASHBACK)).isEqualByComparingTo("42.38");
        assertThat(breakdown.gst()).isEqualByComparingTo("15.25");
        assertThat(List.of(ride.lines().size())).containsExactly(5);
    }
}
