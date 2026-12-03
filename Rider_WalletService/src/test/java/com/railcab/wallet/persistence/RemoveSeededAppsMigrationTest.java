package com.railcab.wallet.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLWarning;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * V8 removes the apps V1 seeded (MATRIMONY, BESTRIDE, FOOD) only where nothing references them. Each test migrates a fresh
 * database of one embedded PostgreSQL to V7, adds the data of its scenario, then applies V8 (real Flyway, real scripts).
 */
class RemoveSeededAppsMigrationTest {

    private static final String BEFORE = "7";
    private static final String V8_SCRIPT = "/db/migration/V8__remove_unused_seeded_apps.sql";
    private static final String TENANT = "default";
    private static final Instant NOW = Instant.parse("2026-10-25T06:00:00Z");
    private static final AtomicInteger DATABASES = new AtomicInteger();

    private static EmbeddedPostgres pg;

    @BeforeAll
    static void start() throws IOException {
        pg = EmbeddedPostgres.builder().start();
    }

    @AfterAll
    static void stop() throws IOException {
        pg.close();
    }

    // ------------------------------------------------------------------ scenarios

    @Test
    void emptyDatabaseEndsWithNoApps() throws Exception {
        DataSource ds = freshDatabase();
        flyway(ds, null).migrate();

        assertThat(apps(ds)).isEmpty();
        assertThat(strings(ds, "select max(version::int)::text from flyway_schema_history where success"))
                .containsExactly("23");
    }

    @Test
    void liveMatrimonyIsKeptWithItsMoneyAndTheUnusedAppsGo() throws Exception {
        DataSource ds = migratedToV7();
        // Today's production state: an OFFLINE_COLLECTION of 10000.00 under MATRIMONY.
        UUID collector = account(ds, "CC-1", "AGENT", "staff-1", "COLLECTOR_CASH", null, "DEBIT", "10000.00");
        UUID revenue = account(ds, "SYS-REV-MATRIMONY", "SYSTEM", "SYSTEM", "SYS_APP_REVENUE", "MATRIMONY", "CREDIT",
                "10000.00");
        UUID journal = journal(ds, "OFFLINE_COLLECTION", "MATRIMONY", "10000.00");
        entry(ds, journal, collector, "DEBIT", "10000.00", "MATRIMONY", "10000.00");
        entry(ds, journal, revenue, "CREDIT", "10000.00", "MATRIMONY", "10000.00");

        flyway(ds, null).migrate();

        assertThat(apps(ds)).containsExactly("MATRIMONY");
        assertThat(count(ds, "select count(*) from ledger_account")).isEqualTo(2);
        assertThat(count(ds, "select count(*) from journal")).isEqualTo(1);
        assertThat(count(ds, "select count(*) from ledger_entry")).isEqualTo(2);
        assertThat(strings(ds, "select balance::text from ledger_account where account_no = 'SYS-REV-MATRIMONY'"))
                .containsExactly("10000.00");
    }

    @Test
    void unusedEmptySystemAccountIsRemovedSoItsAppCanGo() throws Exception {
        DataSource ds = migratedToV7();
        account(ds, "SYS-ISS-BESTRIDE", "SYSTEM", "SYSTEM", "SYS_ISSUANCE", "BESTRIDE", "DEBIT", "0");
        account(ds, "SYS-REV-BESTRIDE", "SYSTEM", "SYSTEM", "SYS_APP_REVENUE", "BESTRIDE", "CREDIT", "0");

        flyway(ds, null).migrate();

        assertThat(apps(ds)).isEmpty();
        assertThat(count(ds, "select count(*) from ledger_account")).isZero();
    }

    @Test
    void systemAccountWithEntriesOrBalanceBlocksTheRemoval() throws Exception {
        DataSource ds = migratedToV7();
        // FOOD: back to a zero balance, but it has a posting history, so the account and the app stay.
        UUID customer = account(ds, "CW-1", "CUSTOMER", "cust-1", "CUSTOMER_WALLET", null, "CREDIT", "0");
        UUID issuance = account(ds, "SYS-ISS-FOOD", "SYSTEM", "SYSTEM", "SYS_ISSUANCE", "FOOD", "DEBIT", "0");
        UUID grant = journal(ds, "ADMIN_GRANT", "FOOD", "5.00");
        entry(ds, grant, issuance, "DEBIT", "5.00", "FOOD", "5.00");
        entry(ds, grant, customer, "CREDIT", "5.00", "FOOD", "5.00");
        // BESTRIDE: no entries, but a non-zero balance, so the account is never deleted.
        account(ds, "SYS-REV-BESTRIDE", "SYSTEM", "SYSTEM", "SYS_APP_REVENUE", "BESTRIDE", "CREDIT", "3.00");

        flyway(ds, null).migrate();

        assertThat(apps(ds)).containsExactly("BESTRIDE", "FOOD");
        assertThat(strings(ds, "select account_no from ledger_account order by account_no"))
                .containsExactly("CW-1", "SYS-ISS-FOOD", "SYS-REV-BESTRIDE");
        assertThat(count(ds, "select count(*) from ledger_entry")).isEqualTo(2);
    }

    @Test
    void plainAppCodeColumnWithoutForeignKeyAlsoKeepsTheApp() throws Exception {
        DataSource ds = migratedToV7();
        // wallet_treasury.app_code has no foreign key: the generic column scan must still see it.
        exec(ds, "insert into wallet_treasury (tenant_id, app_code, balance, updated_at) values (?, 'FOOD', 0, ?)",
                TENANT, ts());

        flyway(ds, null).migrate();

        assertThat(apps(ds)).containsExactly("FOOD");
    }

    @Test
    void runningTheScriptAgainChangesNothingAndNamesTheKeptApp() throws Exception {
        DataSource ds = migratedToV7();
        UUID revenue = account(ds, "SYS-REV-MATRIMONY", "SYSTEM", "SYSTEM", "SYS_APP_REVENUE", "MATRIMONY", "CREDIT",
                "10.00");
        UUID customer = account(ds, "CW-2", "CUSTOMER", "cust-2", "CUSTOMER_WALLET", null, "CREDIT", "0");
        UUID journal = journal(ds, "CONSUME", "MATRIMONY", "10.00");
        entry(ds, journal, customer, "DEBIT", "10.00", "MATRIMONY", "0");
        entry(ds, journal, revenue, "CREDIT", "10.00", "MATRIMONY", "10.00");
        flyway(ds, null).migrate();

        List<String> notices = runScript(ds);

        assertThat(apps(ds)).containsExactly("MATRIMONY");
        assertThat(count(ds, "select count(*) from ledger_account")).isEqualTo(2);
        assertThat(count(ds, "select count(*) from ledger_entry")).isEqualTo(2);
        assertThat(notices).anySatisfy(n -> assertThat(n)
                .contains("kept seeded app MATRIMONY").contains("ledger_entry.app_code").contains("journal.app_code"));
    }

    // ------------------------------------------------------------------ helpers

    private static DataSource freshDatabase() throws SQLException {
        String name = "v8_" + DATABASES.incrementAndGet();
        exec(pg.getPostgresDatabase(), "create database " + name);
        return pg.getDatabase("postgres", name);
    }

    private static DataSource migratedToV7() throws SQLException {
        DataSource ds = freshDatabase();
        flyway(ds, BEFORE).migrate();
        assertThat(apps(ds)).containsExactly("BESTRIDE", "FOOD", "MATRIMONY");
        return ds;
    }

    private static Flyway flyway(DataSource ds, String target) {
        var config = Flyway.configure().dataSource(ds).locations("classpath:db/migration");
        if (target != null) {
            config.target(target);
        }
        return config.load();
    }

    private static List<String> runScript(DataSource ds) throws IOException, SQLException {
        String sql;
        try (InputStream in = RemoveSeededAppsMigrationTest.class.getResourceAsStream(V8_SCRIPT)) {
            assertThat(in).as(V8_SCRIPT).isNotNull();
            sql = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        List<String> notices = new ArrayList<>();
        try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
            st.execute(sql);
            for (SQLWarning w = st.getWarnings(); w != null; w = w.getNextWarning()) {
                notices.add(w.getMessage());
            }
        }
        return notices;
    }

    private static List<String> apps(DataSource ds) throws SQLException {
        return strings(ds, "select app_code from wallet_app order by app_code");
    }

    private static UUID account(DataSource ds, String accountNo, String ownerType, String ownerId, String type,
                                String appCode, String normalSide, String balance) throws SQLException {
        UUID id = UUID.randomUUID();
        exec(ds, "insert into ledger_account (id, account_no, owner_type, owner_id, account_type, app_code, tenant_id, "
                        + "normal_side, balance, created_at, updated_at) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                id, accountNo, ownerType, ownerId, type, appCode, TENANT, normalSide, new BigDecimal(balance), ts(), ts());
        return id;
    }

    private static UUID journal(DataSource ds, String type, String appCode, String total) throws SQLException {
        UUID id = UUID.randomUUID();
        exec(ds, "insert into journal (id, tenant_id, journal_type, idempotency_scope, idempotency_key, request_hash, "
                        + "app_code, initiated_by_user_id, initiated_by_role, status, total_amount, posted_at) "
                        + "values (?, ?, ?, 'test', ?, 'hash', ?, 'admin-1', 'ADMIN', 'POSTED', ?, ?)",
                id, TENANT, type, id.toString(), appCode, new BigDecimal(total), ts());
        return id;
    }

    private static void entry(DataSource ds, UUID journal, UUID account, String direction, String amount,
                              String appCode, String balanceAfter) throws SQLException {
        exec(ds, "insert into ledger_entry (id, journal_id, account_id, direction, amount, app_code, balance_after, "
                        + "posted_at) values (?, ?, ?, ?, ?, ?, ?, ?)",
                UUID.randomUUID(), journal, account, direction, new BigDecimal(amount), appCode,
                new BigDecimal(balanceAfter), ts());
    }

    private static Timestamp ts() {
        return Timestamp.from(NOW);
    }

    private static long count(DataSource ds, String sql) throws SQLException {
        return Long.parseLong(strings(ds, sql).get(0));
    }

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
}
