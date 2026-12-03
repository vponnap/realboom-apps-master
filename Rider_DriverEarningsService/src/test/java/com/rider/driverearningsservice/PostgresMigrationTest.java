package com.rider.driverearningsservice;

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
 * Runs the real Flyway scripts of Rider_DriverEarningsService on a real PostgreSQL (embedded binaries, no Docker): the whole chain must
 * apply from an empty database, end at the highest script version, and create the tenant_id objects (V3) and the amount currency
 * columns with their backfill and checks (V4).
 */
class PostgresMigrationTest {

    private static final String LATEST = "4";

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
            for (String table : List.of("driver_payouts", "driver_incentives")) {
                assertThat(strings(ds, "select column_name from information_schema.columns "
                        + "where table_schema = 'public' and table_name = ? and column_name = 'tenant_id'", table))
                        .as("tenant_id on %s", table).containsExactly("tenant_id");
            }
            assertThat(strings(ds, "select indexname from pg_indexes where schemaname = 'public'"))
                    .contains("idx_driver_payouts_tenant", "idx_driver_incentives_tenant");
        }
    }

    @Test
    void v4AddsACurrencyNextToEveryAmountBackfillsInrAndKeepsTheTwoTogether() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = pg.getPostgresDatabase();
            Flyway.configure().dataSource(ds).locations("classpath:db/migration").target("3").load().migrate();
            exec(ds, "insert into driver_payouts (id, driver_id, requested_amount, status) values ('p1', 'd1', 250.50, 'PENDING')");
            exec(ds, "insert into driver_incentives (id, driver_id, rule_name, bonus_amount, status) "
                    + "values ('i1', 'd1', 'HIGH_RATING', 150.00, 'PENDING')");

            Flyway.configure().dataSource(ds).locations("classpath:db/migration").load().migrate();

            assertThat(strings(ds, "select data_type || ':' || character_maximum_length from information_schema.columns "
                    + "where table_name = 'driver_payouts' and column_name = 'requested_amount_currency'"))
                    .containsExactly("character varying:3");
            assertThat(strings(ds, "select data_type || ':' || character_maximum_length from information_schema.columns "
                    + "where table_name = 'driver_incentives' and column_name = 'bonus_amount_currency'"))
                    .containsExactly("character varying:3");
            // The amounts keep their exact type and value.
            assertThat(strings(ds, "select data_type || ':' || numeric_precision || ',' || numeric_scale from information_schema.columns "
                    + "where table_name in ('driver_payouts', 'driver_incentives') "
                    + "and column_name in ('requested_amount', 'bonus_amount') order by table_name"))
                    .containsExactly("numeric:14,2", "numeric:14,2");
            assertThat(strings(ds, "select requested_amount::text || ' ' || requested_amount_currency from driver_payouts where id = 'p1'"))
                    .containsExactly("250.50 INR");
            assertThat(strings(ds, "select bonus_amount::text || ' ' || bonus_amount_currency from driver_incentives where id = 'i1'"))
                    .containsExactly("150.00 INR");

            assertThatThrownBy(() -> exec(ds,
                    "insert into driver_payouts (id, driver_id, requested_amount, status) values ('p2', 'd1', 100.00, 'PENDING')"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ck_driver_payouts_requested_currency");
            assertThatThrownBy(() -> exec(ds, "insert into driver_incentives (id, driver_id, rule_name, bonus_amount, status) "
                    + "values ('i2', 'd1', 'TRIP_COUNT', 100.00, 'PENDING')"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ck_driver_incentives_bonus_currency");

            exec(ds, "insert into driver_payouts (id, driver_id, requested_amount, requested_amount_currency, status) "
                    + "values ('p3', 'd1', 100.00, 'AED', 'PENDING')");
            exec(ds, "insert into driver_incentives (id, driver_id, rule_name, bonus_amount, bonus_amount_currency, status) "
                    + "values ('i3', 'd1', 'TRIP_COUNT', 100.00, 'AED', 'PENDING')");
            assertThat(strings(ds, "select requested_amount_currency from driver_payouts where id = 'p3'")).containsExactly("AED");
            assertThat(strings(ds, "select bonus_amount_currency from driver_incentives where id = 'i3'")).containsExactly("AED");
        }
    }
}
