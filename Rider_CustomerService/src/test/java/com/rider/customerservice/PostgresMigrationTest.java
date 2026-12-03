package com.rider.customerservice;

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
 * Runs the real Flyway scripts of Rider_CustomerService on a real PostgreSQL (embedded binaries, no Docker):
 * V6 adds tenant_id, V7 turns phone / GSTIN / promo code uniqueness into per-organization partial unique indexes,
 * V9 gives every amount its own currency column (and makes customers.wallet_balance exact).
 */
class PostgresMigrationTest {

    private static final String LATEST = "10";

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

    private static void customer(DataSource ds, String id, String tenant, String phone) throws SQLException {
        exec(ds, "insert into customers (id, phone_number, tenant_id) values (?, ?, ?)", id, phone, tenant);
    }

    private static void account(DataSource ds, String id, String tenant, String gstin) throws SQLException {
        exec(ds, "insert into corporate_accounts (id, gstin, tenant_id) values (?, ?, ?)", id, gstin, tenant);
    }

    private static void promo(DataSource ds, String id, String tenant, String code) throws SQLException {
        exec(ds, "insert into promo_codes (id, code, tenant_id) values (?, ?, ?)", id, code, tenant);
    }

    @Test
    void migratesFromEmptyAndCreatesTheNewObjects() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = migrated(pg);

            assertThat(strings(ds, "select max(version::int)::text from flyway_schema_history where success"))
                    .containsExactly(LATEST);
            assertThat(strings(ds, "select version from flyway_schema_history where success order by installed_rank desc limit 1"))
                    .containsExactly(LATEST);
            for (String table : List.of("customers", "customer_support_tickets", "corporate_accounts",
                    "corporate_employees", "user_feedbacks", "promo_codes", "promo_code_usages", "customer_rating_by_driver")) {
                assertThat(strings(ds, "select column_name from information_schema.columns "
                        + "where table_name = ? and column_name = 'tenant_id'", table))
                        .as("tenant_id on %s", table).containsExactly("tenant_id");
            }
            assertThat(strings(ds, "select indexname from pg_indexes where schemaname = 'public'"))
                    .contains("idx_customers_welcome_credits_pending", "idx_customer_rating_by_driver_tenant_customer");
            assertThat(strings(ds, "select indexname from pg_indexes where schemaname = 'public'")).contains(
                    "idx_customers_tenant", "idx_customer_support_tickets_tenant", "idx_corporate_accounts_tenant",
                    "idx_corporate_employees_tenant", "idx_user_feedbacks_tenant", "idx_promo_code_usages_tenant",
                    "ux_customers_phone_unowned", "ux_customers_tenant_phone",
                    "ux_corporate_accounts_gstin_unowned", "ux_corporate_accounts_tenant_gstin",
                    "ux_promo_codes_code_shared", "ux_promo_codes_tenant_code");
            for (String index : List.of("ux_customers_phone_unowned", "ux_customers_tenant_phone",
                    "ux_corporate_accounts_gstin_unowned", "ux_corporate_accounts_tenant_gstin",
                    "ux_promo_codes_code_shared", "ux_promo_codes_tenant_code")) {
                assertThat(strings(ds, "select indexdef from pg_indexes where indexname = ?", index))
                        .as(index).singleElement().asString().contains("UNIQUE").contains("WHERE");
            }
            assertThat(strings(ds, "select conname from pg_constraint where conname in "
                    + "('customers_phone_number_key', 'corporate_accounts_gstin_key', 'promo_codes_code_key')")).isEmpty();
            // firebase_uid stays unique platform-wide.
            assertThat(strings(ds, "select conname from pg_constraint where conname = 'customers_firebase_uid_key'"))
                    .containsExactly("customers_firebase_uid_key");
            // One driver rating of the customer per ride.
            assertThat(strings(ds, "select conname from pg_constraint where conname = 'ux_customer_rating_by_driver_ride'"))
                    .containsExactly("ux_customer_rating_by_driver_ride");
        }
    }

    @Test
    void phoneIsUniquePerOrganization() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = migrated(pg);

            customer(ds, "c1", "org-a", "9876543210");
            customer(ds, "c2", "org-b", "9876543210");
            customer(ds, "c3", null, "9876543210");
            assertThatThrownBy(() -> customer(ds, "c4", "org-a", "9876543210"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ux_customers_tenant_phone");
            assertThatThrownBy(() -> customer(ds, "c5", null, "9876543210"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ux_customers_phone_unowned");
            // NULL phone numbers stay unrestricted.
            customer(ds, "c6", "org-a", null);
            customer(ds, "c7", "org-a", null);
            customer(ds, "c8", null, null);
            customer(ds, "c9", null, null);
        }
    }

    @Test
    void gstinIsUniquePerOrganization() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = migrated(pg);

            account(ds, "a1", "org-a", "29ABCDE1234F1Z5");
            account(ds, "a2", "org-b", "29ABCDE1234F1Z5");
            account(ds, "a3", null, "29ABCDE1234F1Z5");
            assertThatThrownBy(() -> account(ds, "a4", "org-a", "29ABCDE1234F1Z5"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ux_corporate_accounts_tenant_gstin");
            assertThatThrownBy(() -> account(ds, "a5", null, "29ABCDE1234F1Z5"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ux_corporate_accounts_gstin_unowned");
            account(ds, "a6", "org-a", null);
            account(ds, "a7", "org-a", null);
            account(ds, "a8", null, null);
            account(ds, "a9", null, null);
        }
    }

    @Test
    void promoCodeIsUniquePerOrganizationAndAmongSharedPromos() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = migrated(pg);

            promo(ds, "p1", "org-a", "WELCOME");
            promo(ds, "p2", "org-b", "WELCOME");
            promo(ds, "p3", null, "WELCOME");
            assertThatThrownBy(() -> promo(ds, "p4", "org-a", "WELCOME"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ux_promo_codes_tenant_code");
            assertThatThrownBy(() -> promo(ds, "p5", null, "WELCOME"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ux_promo_codes_code_shared");
        }
    }

    @Test
    void amountsGetTheirOwnCurrencyBackfilledAsInrWhereSet() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = pg.getPostgresDatabase();
            Flyway.configure().dataSource(ds).locations("classpath:db/migration").target("8").load().migrate();
            exec(ds, "insert into customers (id, wallet_balance) values ('c1', 12.34567), ('c2', null)");
            exec(ds, "insert into corporate_accounts (id, credit_limit, used_credit) values ('a1', 5000, 0), ('a2', null, null)");
            exec(ds, "insert into promo_codes (id, code, discount_type, discount_value, max_discount_amount, min_order_amount) values "
                    + "('p1', 'FLAT50', 'FLAT', 50, null, 100), ('p2', 'PCT10', 'PERCENTAGE', 10, 75, 0)");
            exec(ds, "insert into promo_code_usages (id, discount_amount) values ('u1', 50), ('u2', null)");

            Flyway.configure().dataSource(ds).locations("classpath:db/migration").load().migrate();

            assertThat(strings(ds, "select data_type || '(' || numeric_precision || ',' || numeric_scale || ')' "
                    + "from information_schema.columns where table_name = 'customers' and column_name = 'wallet_balance'"))
                    .containsExactly("numeric(19,4)");
            assertThat(strings(ds, "select wallet_balance::text || '/' || coalesce(wallet_balance_currency, '-') from customers order by id"))
                    .containsExactly("12.3457/INR", null);
            assertThat(strings(ds, "select coalesce(wallet_balance_currency, '-') from customers where id = 'c2'"))
                    .containsExactly("-");
            assertThat(strings(ds, "select coalesce(credit_limit_currency, '-') || '/' || coalesce(used_credit_currency, '-') "
                    + "from corporate_accounts order by id")).containsExactly("INR/INR", "-/-");
            assertThat(strings(ds, "select coalesce(discount_value_currency, '-') || '/' || coalesce(max_discount_amount_currency, '-') "
                    + "|| '/' || coalesce(min_order_amount_currency, '-') from promo_codes order by id"))
                    .containsExactly("INR/-/INR", "-/INR/INR");
            assertThat(strings(ds, "select coalesce(discount_amount_currency, '-') from promo_code_usages order by id"))
                    .containsExactly("INR", "-");
            for (String column : List.of("wallet_balance_currency", "credit_limit_currency", "used_credit_currency",
                    "discount_value_currency", "max_discount_amount_currency", "min_order_amount_currency", "discount_amount_currency")) {
                assertThat(strings(ds, "select data_type || '(' || character_maximum_length || ')' from information_schema.columns "
                        + "where column_name = ?", column)).as(column).containsExactly("character varying(3)");
            }
        }
    }

    @Test
    void checksKeepEachAmountAndItsCurrencyTogether() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = migrated(pg);

            assertThatThrownBy(() -> exec(ds, "insert into customers (id, wallet_balance) values ('c1', 1)"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ck_customers_wallet_balance_currency");
            assertThatThrownBy(() -> exec(ds, "insert into customers (id, wallet_balance_currency) values ('c2', 'INR')"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ck_customers_wallet_balance_currency");
            assertThatThrownBy(() -> exec(ds, "insert into corporate_accounts (id, credit_limit, used_credit, used_credit_currency) "
                    + "values ('a1', 10, 0, 'INR')"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ck_corporate_accounts_credit_limit_currency");
            assertThatThrownBy(() -> exec(ds, "insert into corporate_accounts (id, credit_limit, credit_limit_currency, used_credit) "
                    + "values ('a2', 10, 'INR', 0)"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ck_corporate_accounts_used_credit_currency");
            exec(ds, "insert into corporate_accounts (id, credit_limit, credit_limit_currency, used_credit, used_credit_currency) "
                    + "values ('a3', 10, 'AED', 0, 'AED')");
            // A flat discount needs a currency, a percentage must not have one.
            assertThatThrownBy(() -> exec(ds, "insert into promo_codes (id, code, discount_type, discount_value) values ('p1', 'F', 'FLAT', 5)"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ck_promo_codes_discount_value_currency");
            assertThatThrownBy(() -> exec(ds, "insert into promo_codes (id, code, discount_type, discount_value, discount_value_currency) "
                    + "values ('p2', 'P', 'PERCENTAGE', 5, 'INR')"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ck_promo_codes_discount_value_currency");
            assertThatThrownBy(() -> exec(ds, "insert into promo_codes (id, code, max_discount_amount) values ('p3', 'M', 5)"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ck_promo_codes_max_discount_amount_currency");
            assertThatThrownBy(() -> exec(ds, "insert into promo_codes (id, code, min_order_amount_currency) values ('p4', 'N', null)"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ck_promo_codes_min_order_amount_currency");
            // The minimum order amount defaults to 0, and its currency defaults with it.
            exec(ds, "insert into promo_codes (id, code, discount_type, discount_value) values ('p5', 'PCT', 'PERCENTAGE', 5)");
            assertThat(strings(ds, "select min_order_amount_currency from promo_codes where id = 'p5'")).containsExactly("INR");
            assertThatThrownBy(() -> exec(ds, "insert into promo_code_usages (id, discount_amount) values ('u1', 5)"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ck_promo_code_usages_discount_amount_currency");
        }
    }
}
