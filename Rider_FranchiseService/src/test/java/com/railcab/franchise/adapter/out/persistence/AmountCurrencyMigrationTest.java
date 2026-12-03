package com.railcab.franchise.adapter.out.persistence;

import com.railcab.franchise.support.PostgresTestDatabase;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * V14 gives every amount of commission plan lines, referral plans and package lines its own currency: existing amounts are filled
 * in (a package line from its template, the others in INR), an empty amount gets no currency, and from then on an amount and its
 * currency are always stored together.
 */
class AmountCurrencyMigrationTest {

    private PostgresTestDatabase beforeV14() {
        PostgresTestDatabase db = PostgresTestDatabase.fresh();
        Flyway old = Flyway.configure().dataSource(db.dataSource()).locations("classpath:db/migration").cleanDisabled(false).target("13").load();
        old.clean();
        old.migrate();
        return db;
    }

    private void migrate(PostgresTestDatabase db) {
        Flyway.configure().dataSource(db.dataSource()).locations("classpath:db/migration").load().migrate();
    }

    private static void oldRows(JdbcTemplate jdbc) {
        jdbc.update("insert into commission_plan (id, tenant_id, vertical, plan_version, effective_from, gst_treatment, rounding_mode,"
                + " remainder_party, created_at, updated_at) values ('cp-1', 'org-a', 'RIDE', 1, date '2026-01-01', 'NOT_APPLICABLE', 'HALF_UP', 'OWNER', now(), now())");
        jdbc.update("insert into commission_plan_line (plan_id, tenant_id, party, basis_points, min_amount, max_amount, value_type, fixed_amount)"
                + " values ('cp-1', 'org-a', 'AGENT', 1000, 10.00, null, 'PERCENTAGE', null)");
        jdbc.update("insert into commission_plan_line (plan_id, tenant_id, party, basis_points, min_amount, max_amount, value_type, fixed_amount)"
                + " values ('cp-1', 'org-a', 'OWNER', 0, null, null, 'FIXED', 250.00)");
        jdbc.update("insert into referral_plan (id, tenant_id, scope_level, value_type, basis_points, fixed_amount, rule_version, effective_from,"
                + " created_at, updated_at) values ('rp-1', 'org-a', 'PLATFORM', 'FIXED', 0, 99.50, 1, date '2026-01-01', now(), now())");
        jdbc.update("insert into franchise_package_template (id, tenant_id, name, application_code, agent_places, fee_type, fee_amount, gst_treatment,"
                + " currency, created_at, updated_at) values ('pk-usd', 'org-a', 'Gold', 'MATRIMONY', 5, 'FIXED', 1000, 'NOT_APPLICABLE', 'USD', now(), now())");
        jdbc.update("insert into franchise_package_template (id, tenant_id, name, application_code, agent_places, fee_type, fee_amount, gst_treatment,"
                + " currency, created_at, updated_at) values ('pk-none', 'org-a', 'Silver', 'MATRIMONY', 5, 'FIXED', 500, 'NOT_APPLICABLE', null, now(), now())");
        jdbc.update("insert into franchise_package_template_line (template_id, tenant_id, party, value_type, basis_points, fixed_amount, min_amount, max_amount)"
                + " values ('pk-usd', 'org-a', 'AGENT', 'PERCENTAGE', 500, null, 1.00, 20.00)");
        jdbc.update("insert into franchise_package_template_line (template_id, tenant_id, party, value_type, basis_points, fixed_amount, min_amount, max_amount)"
                + " values ('pk-none', 'org-a', 'AGENT', 'FIXED', 0, 75.00, null, null)");
    }

    @Test
    void existingAmountsGetTheirCurrencyAndEmptyAmountsGetNone() {
        PostgresTestDatabase db = beforeV14();
        JdbcTemplate jdbc = db.jdbc().getJdbcTemplate();
        oldRows(jdbc);

        migrate(db);

        Map<String, Object> agentLine = jdbc.queryForMap("select * from commission_plan_line where party = 'AGENT'");
        assertThat(agentLine).containsEntry("min_amount_currency", "INR").containsEntry("max_amount_currency", null)
                .containsEntry("fixed_amount_currency", null);
        assertThat(jdbc.queryForMap("select * from commission_plan_line where party = 'OWNER'")).containsEntry("fixed_amount_currency", "INR");
        assertThat(jdbc.queryForMap("select * from referral_plan where id = 'rp-1'")).containsEntry("fixed_amount_currency", "INR")
                .containsEntry("min_amount_currency", null);
        assertThat(jdbc.queryForMap("select * from franchise_package_template_line where template_id = 'pk-usd'"))
                .as("a package line takes its template's currency").containsEntry("min_amount_currency", "USD").containsEntry("max_amount_currency", "USD")
                .containsEntry("fixed_amount_currency", null);
        assertThat(jdbc.queryForMap("select * from franchise_package_template_line where template_id = 'pk-none'"))
                .as("a template with no currency gives INR").containsEntry("fixed_amount_currency", "INR");
        assertThat(jdbc.queryForObject("select count(*) from commission_plan_line", Integer.class)).as("no row lost").isEqualTo(2);
    }

    @Test
    void anAmountAndItsCurrencyAreAlwaysStoredTogether() {
        PostgresTestDatabase db = beforeV14();
        JdbcTemplate jdbc = db.jdbc().getJdbcTemplate();
        oldRows(jdbc);
        migrate(db);

        assertThatThrownBy(() -> jdbc.update("update referral_plan set fixed_amount_currency = null where id = 'rp-1'"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("update commission_plan_line set max_amount = 5.00 where party = 'AGENT'"))
                .as("an amount without its currency").isInstanceOf(DataIntegrityViolationException.class);
        jdbc.update("update commission_plan_line set max_amount = 5.00, max_amount_currency = 'INR' where party = 'AGENT'");
        assertThat(jdbc.queryForObject("select max_amount_currency from commission_plan_line where party = 'AGENT'", String.class)).isEqualTo("INR");
    }
}
