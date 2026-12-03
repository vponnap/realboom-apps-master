package com.railcab.wallet.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

/**
 * Runs the real Flyway scripts of Rider_WalletService on a real PostgreSQL (embedded binaries, no Docker): the whole chain must
 * apply from an empty database, end at the highest script version, and create this round's tenant_id objects.
 */
class PostgresMigrationTest {

    private static final String LATEST = "23";

    private static List<String> strings(DataSource ds, String sql, Object... args) throws SQLException {
        try (Connection c = ds.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) {
                ps.setObject(i + 1, args[i]);
            }
            List<String> out = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(rs.getString(1));
                }
            }
            return out;
        }
    }

    private static void exec(DataSource ds, String sql, Object... args) throws SQLException {
        try (Connection c = ds.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) {
                ps.setObject(i + 1, args[i]);
            }
            ps.executeUpdate();
        }
    }

    private static DataSource migrated(EmbeddedPostgres pg) {
        DataSource ds = pg.getPostgresDatabase();
        Flyway.configure().dataSource(ds).locations("classpath:db/migration").load().migrate();
        return ds;
    }

    @Test
    void migratesFromEmptyAndCreatesTheTenantObjects() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = migrated(pg);

            assertThat(strings(ds, "select max(version::int)::text from flyway_schema_history where success"))
                    .containsExactly(LATEST);
            assertThat(strings(ds, "select version from flyway_schema_history where success order by installed_rank desc limit 1"))
                    .containsExactly(LATEST);
            for (String table : List.of("commission_rule_archive", "earnings_payout")) {
                assertThat(strings(ds, "select column_name from information_schema.columns "
                        + "where table_schema = 'public' and table_name = ? and column_name = 'tenant_id'", table))
                        .as("tenant_id on %s", table).containsExactly("tenant_id");
            }
            // V22: the commission rules are archived; the engine's lookup indexes and its link to wallet_app are gone
            assertThat(strings(ds, "select table_name from information_schema.tables where table_schema = 'public' "
                    + "and table_name like 'commission_rule%'")).containsExactly("commission_rule_archive");
            assertThat(strings(ds, "select indexname from pg_indexes where schemaname = 'public' and indexname like 'idx_commission_rule%'"))
                    .isEmpty();
            assertThat(strings(ds, "select column_name from information_schema.columns where table_schema = 'public' "
                    + "and table_name = 'float_terms' and column_name in ('tenant_id', 'alert_threshold', 'credit_limit_set_by')"))
                    .containsExactlyInAnyOrder("tenant_id", "alert_threshold", "credit_limit_set_by");
            // V18-V20: franchise owners, sale settlement, payouts
            assertThat(strings(ds, "select column_name from information_schema.columns where table_schema = 'public' "
                    + "and table_name = 'journal' and column_name in ('settlement_status', 'settled_at')"))
                    .containsExactlyInAnyOrder("settlement_status", "settled_at");
            assertThat(strings(ds, "select indexname from pg_indexes where schemaname = 'public'"))
                    .contains("idx_journal_pending_settlement", "uk_journal_sale_settlement", "uk_earnings_payout_key",
                            "uk_journal_earnings_payout_ref");
            assertThat(strings(ds, "select pg_get_constraintdef(oid) from pg_constraint where conname = 'ck_ledger_account_owner_type'"))
                    .singleElement().asString().contains("FRANCHISE");
        }
    }

    private static void journal(DataSource ds, String key, String type, String user, String status) throws SQLException {
        exec(ds, "insert into journal (id, tenant_id, journal_type, idempotency_scope, idempotency_key, request_hash, app_code, "
                + "initiated_by_user_id, initiated_by_role, subject_user_id, status, total_amount, posted_at) "
                + "values (gen_random_uuid(), 'org-a', ?, 'SERVICE', ?, 'h', 'APP', 'svc', 'SERVICE', ?, ?, 10, now())",
                type, key, user, status);
    }

    @Test
    void v19MarksEverySaleBookedBeforeItSettledAndV18AcceptsFranchiseOwners() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = migratedTo(pg, "17");
            exec(ds, "insert into wallet_app (app_code, display_name, enabled, can_issue, can_consume) values ('APP', 'App', true, true, true)");
            journal(ds, "s1", "SALE", null, "POSTED");
            journal(ds, "g1", "ADMIN_GRANT", "u1", "POSTED");

            DataSource after = migratedTo(pg, "20");

            assertThat(strings(after, "select journal_type || ':' || coalesce(settlement_status, '-') || ':' "
                    + "|| coalesce((settled_at = posted_at)::text, '-') from journal order by journal_type"))
                    .containsExactly("ADMIN_GRANT:-:-", "SALE:SETTLED:true");
            exec(after, "insert into ledger_account (id, account_no, owner_type, owner_id, account_type, app_code, tenant_id, normal_side, "
                    + "balance, credit_limit, created_at, updated_at) values (gen_random_uuid(), 'FE-1', 'FRANCHISE', 'fr-1', "
                    + "'FRANCHISE_EARNINGS', null, 'org-a', 'CREDIT', 0, 0, now(), now())");
            assertThatThrownBy(() -> exec(after, "update ledger_account set balance = -1 where account_no = 'FE-1'"))
                    .hasMessageContaining("ck_ledger_account_franchise_non_negative");
            assertThatThrownBy(() -> exec(after, "update journal set settlement_status = 'LATER'"))
                    .hasMessageContaining("ck_journal_settlement_status");
        }
    }

    @Test
    void onlyOnePostedOpeningBalancePerUserAndApp_aReversedOneFreesTheSlot() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = migrated(pg);
            exec(ds, "insert into wallet_app (app_code, display_name, enabled, can_issue, can_consume) values ('APP', 'App', true, true, true)");

            journal(ds, "k1", "OPENING_BALANCE", "u1", "POSTED");
            assertThatThrownBy(() -> journal(ds, "k2", "OPENING_BALANCE", "u1", "POSTED"))
                    .hasMessageContaining("uk_journal_opening_balance");
            journal(ds, "k3", "OPENING_BALANCE", "u2", "POSTED");            // another user
            journal(ds, "k4", "ADMIN_GRANT", "u1", "POSTED");                // another journal type
            exec(ds, "update journal set status = 'REVERSED' where idempotency_key = 'k1'");
            journal(ds, "k5", "OPENING_BALANCE", "u1", "POSTED");            // the slot is free after a reversal
        }
    }

    @Test
    void v22ArchivesTheCommissionRulesKeepingEveryRowReadOnly() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = migratedTo(pg, "20");
            exec(ds, "insert into wallet_app (app_code, display_name, enabled, can_issue, can_consume) values ('APP', 'App', true, true, true)");
            exec(ds, "insert into commission_rule (id, app_code, trigger_type, rate_type, value, value_currency, effective_from, created_at, "
                    + "updated_at, tenant_id) values ('00000000-0000-0000-0000-0000000000a1', 'APP', 'CUSTOMER_PURCHASE', 'FLAT', 20, 'INR', "
                    + "now(), now(), now(), 'org-a'), ('00000000-0000-0000-0000-0000000000a2', 'APP', 'CUSTOMER_CONSUME', 'PERCENT', 2.5, "
                    + "null, now(), now(), now(), null)");

            DataSource after = migratedTo(pg, "22");

            assertThat(strings(after, "select id || ':' || rate_type || ':' || value || ':' || coalesce(tenant_id, '-') || ':' "
                    + "|| (archived_at is not null) from commission_rule_archive order by id"))
                    .containsExactly("00000000-0000-0000-0000-0000000000a1:FLAT:20.0000:org-a:true",
                            "00000000-0000-0000-0000-0000000000a2:PERCENT:2.5000:-:true");
            assertThat(strings(after, "select conname from pg_constraint where conrelid = 'commission_rule_archive'::regclass "
                    + "and contype = 'f'")).isEmpty();
            // the archive no longer holds the app list: an app with archived rules can be removed
            exec(after, "delete from wallet_app where app_code = 'APP'");
            assertThatThrownBy(() -> exec(after, "update commission_rule_archive set value = 1"))
                    .hasMessageContaining("read-only");
            assertThatThrownBy(() -> exec(after, "delete from commission_rule_archive"))
                    .hasMessageContaining("read-only");
            assertThatThrownBy(() -> exec(after, "insert into commission_rule_archive (id, app_code, trigger_type, rate_type, value, "
                    + "effective_from, created_at, updated_at) values (gen_random_uuid(), 'X', 'CUSTOMER_CONSUME', 'PERCENT', 1, now(), now(), now())"))
                    .hasMessageContaining("read-only");
        }
    }

    private static DataSource migratedTo(EmbeddedPostgres pg, String target) {
        DataSource ds = pg.getPostgresDatabase();
        Flyway.configure().dataSource(ds).locations("classpath:db/migration").target(target).load().migrate();
        return ds;
    }

    /** Every amount column of the wallet and its new currency column (V17). */
    private static final List<String[]> NOT_NULL_AMOUNTS = List.of(
            new String[] {"ledger_account", "balance"}, new String[] {"ledger_account", "credit_limit"},
            new String[] {"journal", "total_amount"},
            new String[] {"ledger_entry", "amount"}, new String[] {"ledger_entry", "balance_after"},
            new String[] {"credit_lot", "original_amount"}, new String[] {"credit_lot", "remaining_amount"},
            new String[] {"lot_allocation", "amount"}, new String[] {"lot_allocation", "refunded_amount"},
            new String[] {"wallet_hold", "amount"}, new String[] {"wallet_hold", "captured_amount"},
            new String[] {"app_ledger_summary", "total_credit"}, new String[] {"app_ledger_summary", "total_debit"},
            new String[] {"cash_handover", "amount"}, new String[] {"wallet_treasury", "balance"},
            new String[] {"wallet_treasury_entry", "amount"}, new String[] {"wallet_treasury_entry", "balance_after"},
            new String[] {"wallet_daily_stats", "amount"});
    private static final List<String[]> NULLABLE_AMOUNTS = List.of(
            new String[] {"commission_rule", "value"}, new String[] {"commission_rule", "max_per_event"},
            new String[] {"wallet_alert_settings", "low_float_threshold"},
            new String[] {"wallet_alert_settings", "large_transfer_threshold"},
            new String[] {"wallet_alert", "amount"}, new String[] {"wallet_dispute", "amount"},
            new String[] {"float_terms", "alert_threshold"});

    @Test
    void v17GivesEveryAmountACurrencyWithoutChangingAnyStoredValue() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = migratedTo(pg, "16");
            exec(ds, "insert into wallet_app (app_code, display_name, enabled, can_issue, can_consume) values ('APP', 'App', true, true, true)");
            exec(ds, "insert into ledger_account (id, account_no, owner_type, owner_id, account_type, app_code, tenant_id, normal_side, "
                    + "balance, credit_limit, created_at, updated_at) values ('00000000-0000-0000-0000-000000000001', 'A1', 'CUSTOMER', "
                    + "'u1', 'CUSTOMER_WALLET', null, 'org-a', 'CREDIT', 125.50, 0, now(), now()), "
                    + "('00000000-0000-0000-0000-000000000002', 'S1', 'SYSTEM', 'SYS', 'SYS_ISSUED', 'APP', 'org-a', 'DEBIT', 125.50, 0, now(), now())");
            journal(ds, "k1", "ADMIN_GRANT", "u1", "POSTED");
            String journalId = strings(ds, "select id::text from journal where idempotency_key = 'k1'").get(0);
            exec(ds, "insert into ledger_entry (id, journal_id, account_id, direction, amount, app_code, balance_after, posted_at) values "
                    + "(gen_random_uuid(), '" + journalId + "'::uuid, '00000000-0000-0000-0000-000000000001', 'CREDIT', 10, 'APP', 125.50, now())");
            exec(ds, "insert into commission_rule (id, app_code, trigger_type, rate_type, value, max_per_event, effective_from, created_at, "
                    + "updated_at, tenant_id) values (gen_random_uuid(), 'APP', 'CUSTOMER_CONSUME', 'PERCENT', 2.5, null, now(), now(), now(), 'org-a'), "
                    + "(gen_random_uuid(), 'APP', 'CUSTOMER_PURCHASE', 'FLAT', 20, 50, now(), now(), now(), 'org-a')");
            exec(ds, "insert into wallet_alert_settings (tenant_id, low_float_threshold, large_transfer_threshold, updated_at) "
                    + "values ('org-a', 500, null, now())");

            DataSource after = migratedTo(pg, "17");
            assertThat(strings(after, "select max(version::int)::text from flyway_schema_history where success")).containsExactly("17");

            for (String[] t : NOT_NULL_AMOUNTS) {
                assertThat(strings(after, "select data_type || ':' || character_maximum_length || ':' || is_nullable || ':' "
                        + "|| coalesce(column_default, '-') from information_schema.columns where table_schema = 'public' "
                        + "and table_name = ? and column_name = ?", t[0], t[1] + "_currency"))
                        .as("%s.%s_currency", t[0], t[1]).containsExactly("character varying:3:NO:'INR'::character varying");
            }
            for (String[] t : NULLABLE_AMOUNTS) {
                assertThat(strings(after, "select data_type || ':' || character_maximum_length || ':' || is_nullable "
                        + "from information_schema.columns where table_schema = 'public' and table_name = ? and column_name = ?",
                        t[0], t[1] + "_currency")).as("%s.%s_currency", t[0], t[1]).containsExactly("character varying:3:YES");
            }
            // amounts keep their exact type and value; existing rows are recorded in INR
            assertThat(strings(after, "select data_type || ':' || numeric_precision || ':' || numeric_scale from information_schema.columns "
                    + "where table_schema = 'public' and table_name = 'ledger_entry' and column_name = 'amount'"))
                    .containsExactly("numeric:18:2");
            assertThat(strings(after, "select account_no || ':' || balance || ':' || balance_currency || ':' || credit_limit_currency "
                    + "from ledger_account order by account_no")).containsExactly("A1:125.50:INR:INR", "S1:125.50:INR:INR");
            assertThat(strings(after, "select amount || ':' || amount_currency || ':' || balance_after || ':' || balance_after_currency "
                    + "from ledger_entry")).containsExactly("10.00:INR:125.50:INR");
            assertThat(strings(after, "select total_amount || ':' || total_amount_currency from journal")).containsExactly("10.00:INR");
            assertThat(strings(after, "select rate_type || ':' || value || ':' || coalesce(value_currency, '-') || ':' "
                    + "|| coalesce(max_per_event::text, '-') || ':' || coalesce(max_per_event_currency, '-') from commission_rule order by rate_type"))
                    .containsExactly("FLAT:20.0000:INR:50.00:INR", "PERCENT:2.5000:-:-:-");
            assertThat(strings(after, "select coalesce(low_float_threshold_currency, '-') || ':' || coalesce(large_transfer_threshold_currency, '-') "
                    + "from wallet_alert_settings")).containsExactly("INR:-");

            // the ledger stays append-only: the migration added the columns without updating a line
            assertThatThrownBy(() -> exec(after, "update ledger_entry set amount_currency = 'AED'"))
                    .hasMessageContaining("append-only");

            // the checks keep a nullable amount and its currency together
            assertThatThrownBy(() -> exec(after, "update wallet_alert_settings set large_transfer_threshold = 900"))
                    .hasMessageContaining("ck_alert_large_currency");
            assertThatThrownBy(() -> exec(after, "update commission_rule set value_currency = 'INR' where rate_type = 'PERCENT'"))
                    .hasMessageContaining("ck_commission_rule_value_currency");
            assertThatThrownBy(() -> exec(after, "update commission_rule set max_per_event_currency = null where rate_type = 'FLAT'"))
                    .hasMessageContaining("ck_commission_rule_max_per_event_currency");
            exec(after, "insert into float_terms (account_id, tenant_id, alert_threshold, updated_at) "
                    + "values ('00000000-0000-0000-0000-000000000001', 'org-a', null, now())");
            assertThatThrownBy(() -> exec(after, "update float_terms set alert_threshold = 5"))
                    .hasMessageContaining("ck_float_terms_threshold_currency");
            assertThatThrownBy(() -> exec(after, "insert into wallet_dispute (id, tenant_id, amount, reason, status, raised_by, raised_at, "
                    + "request_key) values (gen_random_uuid(), 'org-a', 10, 'r', 'OPEN', 'admin', now(), 'k')"))
                    .hasMessageContaining("ck_wallet_dispute_amount_currency");
            assertThatThrownBy(() -> exec(after, "insert into wallet_alert (id, tenant_id, alert_type, dedupe_key, amount, message, status, "
                    + "created_at) values (gen_random_uuid(), 'org-a', 'LOW_FLOAT', 'd', 10, 'm', 'OPEN', now())"))
                    .hasMessageContaining("ck_wallet_alert_amount_currency");
            // a NOT NULL amount's currency can never be cleared
            assertThatThrownBy(() -> exec(after, "update ledger_account set balance_currency = null"))
                    .hasMessageContaining("balance_currency");
        }
    }

}
