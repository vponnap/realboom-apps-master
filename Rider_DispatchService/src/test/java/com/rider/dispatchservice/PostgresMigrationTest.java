package com.rider.dispatchservice;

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
 * Runs the real Flyway scripts of Rider_DispatchService on a real PostgreSQL (embedded binaries, no Docker):
 * V5 adds tenant_id, V6 makes the driver phone number unique per organization, V11 makes the fares exact and gives each
 * amount its currency.
 */
class PostgresMigrationTest {

    private static final String LATEST = "14";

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
        return migratedTo(pg, null);
    }

    /** Migrates to {@code target} (a version), or to the latest when it is null. */
    private static DataSource migratedTo(EmbeddedPostgres pg, String target) {
        DataSource ds = pg.getPostgresDatabase();
        var config = Flyway.configure().dataSource(ds).locations("classpath:db/migration")
                .configuration(java.util.Map.of("flyway.postgresql.transactional.lock", "false"));
        if (target != null) {
            config.target(target);
        }
        config.load().migrate();
        return ds;
    }

    private static void driver(DataSource ds, String id, String tenant, String phone) throws SQLException {
        exec(ds, "insert into drivers (id, phone_number, tenant_id) values (?, ?, ?)", id, phone, tenant);
    }

    @Test
    void migratesFromEmptyAndCreatesTheNewObjects() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = migrated(pg);

            assertThat(strings(ds, "select max(version::int)::text from flyway_schema_history where success"))
                    .containsExactly(LATEST);
            assertThat(strings(ds, "select version from flyway_schema_history where success order by installed_rank desc limit 1"))
                    .containsExactly(LATEST);
            for (String table : List.of("dispatch_search", "driver_ride_request_events", "drivers")) {
                assertThat(strings(ds, "select column_name from information_schema.columns "
                        + "where table_name = ? and column_name = 'tenant_id'", table))
                        .as("tenant_id on %s", table).containsExactly("tenant_id");
            }
            // V9: the ride's operating city on the search, optional
            assertThat(strings(ds, "select data_type || ':' || character_maximum_length || ':' || is_nullable "
                    + "from information_schema.columns where table_name = 'dispatch_search' and column_name = 'city_code'"))
                    .containsExactly("character varying:20:YES");
            // V10: optional date of birth on the driver, payout account in its own organization-scoped table
            assertThat(strings(ds, "select data_type || ':' || is_nullable from information_schema.columns "
                    + "where table_name = 'drivers' and column_name = 'date_of_birth'"))
                    .containsExactly("date:YES");
            assertThat(strings(ds, "select column_name from information_schema.columns "
                    + "where table_name = 'driver_payout_accounts' order by ordinal_position"))
                    .containsExactly("driver_id", "tenant_id", "account_holder_name", "account_number", "ifsc_code",
                            "bank_name", "version", "created_at", "updated_at", "upi_id");
            // V12: the driver's own UPI id, optional
            assertThat(strings(ds, "select data_type || ':' || character_maximum_length || ':' || is_nullable "
                    + "from information_schema.columns where table_name = 'driver_payout_accounts' "
                    + "and column_name = 'upi_id'"))
                    .containsExactly("character varying:100:YES");
            assertThat(strings(ds, "select indexname from pg_indexes where schemaname = 'public'")).contains(
                    "idx_dispatch_search_tenant", "idx_driver_ride_request_events_tenant_ride", "idx_drivers_tenant",
                    "idx_outbox_due", "idx_drre_type_created", "idx_driver_payout_accounts_tenant",
                    "ux_drivers_phone_unowned", "ux_drivers_tenant_phone");
            for (String index : List.of("ux_drivers_phone_unowned", "ux_drivers_tenant_phone")) {
                assertThat(strings(ds, "select indexdef from pg_indexes where indexname = ?", index))
                        .as(index).singleElement().asString().contains("UNIQUE").contains("WHERE");
            }
            assertThat(strings(ds, "select conname from pg_constraint where conname = 'drivers_phone_number_key'")).isEmpty();
        }
    }

    @Test
    void v11MakesTheFaresExactAndGivesEachAmountItsCurrency() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = migratedTo(pg, "10");
            exec(ds, "insert into driver_ride_request_events (id, driver_id, ride_id, event_type, distance_km, fare_amount, "
                    + "total_amount) values ('e1', 'd1', 'r1', 'OFFERED', 4.25, 245.5, 270.75), "
                    + "('e2', 'd1', 'r2', 'OFFERED', 3.0, 99.99, null), "
                    + "('e3', 'd1', 'r3', 'DECLINED', null, null, null)");

            migratedTo(pg, null);

            // the amounts are exact now; distance stays a double
            for (String column : List.of("fare_amount", "total_amount")) {
                assertThat(strings(ds, "select data_type || ':' || numeric_precision || ':' || numeric_scale "
                        + "from information_schema.columns where table_name = 'driver_ride_request_events' "
                        + "and column_name = ?", column)).as(column).containsExactly("numeric:19:4");
                assertThat(strings(ds, "select data_type || ':' || character_maximum_length || ':' || is_nullable "
                        + "from information_schema.columns where table_name = 'driver_ride_request_events' "
                        + "and column_name = ?", column + "_currency")).as(column).containsExactly("character varying:3:YES");
            }
            assertThat(strings(ds, "select data_type from information_schema.columns "
                    + "where table_name = 'driver_ride_request_events' and column_name = 'distance_km'"))
                    .containsExactly("double precision");

            // values unchanged, currency set only where the amount is set
            assertThat(strings(ds, "select id || ':' || coalesce(fare_amount::text, '-') || ':' "
                    + "|| coalesce(fare_amount_currency, '-') || ':' || coalesce(total_amount::text, '-') || ':' "
                    + "|| coalesce(total_amount_currency, '-') from driver_ride_request_events order by id"))
                    .containsExactly("e1:245.5000:INR:270.7500:INR", "e2:99.9900:INR:-:-", "e3:-:-:-:-");

            // the checks keep amount and currency together
            assertThatThrownBy(() -> exec(ds, "insert into driver_ride_request_events (id, fare_amount) values ('e4', 10)"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ck_drre_fare_amount_currency");
            assertThatThrownBy(() -> exec(ds, "insert into driver_ride_request_events (id, total_amount_currency) "
                    + "values ('e5', 'INR')"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ck_drre_total_amount_currency");
            exec(ds, "insert into driver_ride_request_events (id, fare_amount, fare_amount_currency) values ('e6', 10.5, 'AED')");
            assertThat(strings(ds, "select fare_amount::text from driver_ride_request_events where id = 'e6'"))
                    .containsExactly("10.5000");
        }
    }

    @Test
    void driverPhoneIsUniquePerOrganization() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = migrated(pg);

            driver(ds, "d1", "org-a", "9876543210");
            driver(ds, "d2", "org-b", "9876543210");
            driver(ds, "d3", null, "9876543210");
            assertThatThrownBy(() -> driver(ds, "d4", "org-a", "9876543210"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ux_drivers_tenant_phone");
            assertThatThrownBy(() -> driver(ds, "d5", null, "9876543210"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ux_drivers_phone_unowned");
            // NULL phone numbers stay unrestricted.
            driver(ds, "d6", "org-a", null);
            driver(ds, "d7", "org-a", null);
            driver(ds, "d8", null, null);
            driver(ds, "d9", null, null);
        }
    }
}
