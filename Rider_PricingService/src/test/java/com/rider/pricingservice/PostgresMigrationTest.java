package com.rider.pricingservice;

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
 * Runs the real Flyway scripts of Rider_PricingService on a real PostgreSQL (embedded binaries, no Docker): the whole chain must
 * apply from an empty database, end at the highest script version, and create this round's tenant_id objects.
 */
class PostgresMigrationTest {

    private static final String LATEST = "8";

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

    private static DataSource migratedTo(EmbeddedPostgres pg, String version) {
        DataSource ds = pg.getPostgresDatabase();
        Flyway.configure().dataSource(ds).locations("classpath:db/migration").target(version).load().migrate();
        return ds;
    }

    @Test
    void v8RecordsEveryExistingAmountInInrOnlyWhereTheAmountIsSet() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = migratedTo(pg, "7");
            exec(ds, "insert into fare_configs (id) values ('fc')");
            exec(ds, "insert into fare_config_vehicle_rates (fare_config_id, vehicle_type, base_fare, per_km_rate) "
                    + "values ('fc', 'BIKE', 20.50, 8.2500)");
            exec(ds, "insert into promo_codes (id, code, discount_type, discount_value, max_discount_amount) values "
                    + "('flat', 'FLAT10', 'FLAT', 10, null), ('pct', 'PCT20', 'PERCENTAGE', 20, 50), ('none', 'NONE', null, 5, null)");
            exec(ds, "insert into promo_code_usages (id, discount_amount) values ('u1', 12.30), ('u2', null)");
            exec(ds, "insert into geo_zones (id, name, polygon_coordinates, created_at, updated_at, per_km_override) values "
                    + "('z1', 'a', '[]', now(), now(), 9.5), ('z2', 'b', '[]', now(), now(), null)");

            Flyway.configure().dataSource(ds).locations("classpath:db/migration").load().migrate();

            assertThat(strings(ds, "select base_fare || '|' || base_fare_currency || '|' || per_km_rate_currency || '|' "
                    + "|| per_minute_rate_currency || '|' || minimum_fare_currency || '|' || waiting_charge_per_min_currency "
                    + "from fare_config_vehicle_rates")).containsExactly("20.50|INR|INR|INR|INR|INR");
            assertThat(strings(ds, "select id || '|' || coalesce(discount_value_currency, '-') || '|' "
                    + "|| coalesce(max_discount_amount_currency, '-') || '|' || min_order_amount_currency "
                    + "from promo_codes order by id"))
                    .containsExactly("flat|INR|-|INR", "none|INR|-|INR", "pct|-|INR|INR");
            assertThat(strings(ds, "select id || '|' || coalesce(discount_amount_currency, '-') from promo_code_usages order by id"))
                    .containsExactly("u1|INR", "u2|-");
            assertThat(strings(ds, "select id || '|' || base_fare_override_currency || '|' "
                    + "|| coalesce(per_km_override_currency, '-') || '|' || pickup_fee_currency || '|' || drop_fee_currency "
                    + "from geo_zones order by id"))
                    .containsExactly("z1|INR|INR|INR|INR", "z2|INR|-|INR|INR");
            // Amounts keep their exact NUMERIC type and value; every currency column holds three characters.
            assertThat(strings(ds, "select data_type from information_schema.columns where table_name = 'geo_zones' "
                    + "and column_name = 'pickup_fee'")).containsExactly("numeric");
            assertThat(strings(ds, "select distinct character_maximum_length::text from information_schema.columns "
                    + "where table_schema = 'public' and column_name like ?", "%\\_currency")).containsExactly("3");
        }
    }

    @Test
    void v8ChecksKeepEveryAmountAndItsCurrencyTogether() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = migrated(pg);
            exec(ds, "insert into fare_configs (id) values ('fc')");
            // An insert relying on the amounts' defaults (0) gets the default currency too.
            exec(ds, "insert into fare_config_vehicle_rates (fare_config_id, vehicle_type) values ('fc', 'AUTO')");
            exec(ds, "insert into geo_zones (id, name, polygon_coordinates, created_at, updated_at) "
                    + "values ('z', 'n', '[]', now(), now())");
            exec(ds, "insert into promo_codes (id, code, discount_type, discount_value) values ('p', 'P', 'PERCENTAGE', 10)");

            assertThatThrownBy(() -> exec(ds, "insert into fare_config_vehicle_rates (fare_config_id, vehicle_type, "
                    + "base_fare_currency) values ('fc', 'BIKE', null)"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ck_fare_rates_base_fare_currency");
            assertThatThrownBy(() -> exec(ds, "update geo_zones set per_km_override = 5"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ck_geo_zones_per_km_override_currency");
            assertThatThrownBy(() -> exec(ds, "update geo_zones set pickup_fee_currency = null"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ck_geo_zones_pickup_fee_currency");
            assertThatThrownBy(() -> exec(ds, "insert into promo_code_usages (id, discount_amount) values ('u', 1)"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ck_promo_code_usages_discount_amount_currency");
            assertThatThrownBy(() -> exec(ds, "update promo_codes set discount_value_currency = 'INR'"))
                    .as("a percentage has no currency")
                    .isInstanceOf(SQLException.class).hasMessageContaining("ck_promo_codes_discount_value_currency");
            assertThatThrownBy(() -> exec(ds, "update promo_codes set discount_type = 'FLAT'"))
                    .as("a flat amount needs one")
                    .isInstanceOf(SQLException.class).hasMessageContaining("ck_promo_codes_discount_value_currency");
            assertThatThrownBy(() -> exec(ds, "update promo_codes set max_discount_amount = 50"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ck_promo_codes_max_discount_amount_currency");

            exec(ds, "update promo_codes set discount_type = 'FLAT', discount_value_currency = 'USD'");
            exec(ds, "insert into promo_code_usages (id, discount_amount, discount_amount_currency) values ('u', 1, 'USD')");
            assertThat(strings(ds, "select base_fare_currency from fare_config_vehicle_rates")).containsExactly("INR");
        }
    }

    @Test
    void migratesFromEmptyAndCreatesTheTenantObjects() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = migrated(pg);

            assertThat(strings(ds, "select max(version::int)::text from flyway_schema_history where success"))
                    .containsExactly(LATEST);
            assertThat(strings(ds, "select version from flyway_schema_history where success order by installed_rank desc limit 1"))
                    .containsExactly(LATEST);
            for (String table : List.of("fare_configs", "promo_codes", "geo_zones", "promo_code_usages")) {
                assertThat(strings(ds, "select column_name from information_schema.columns "
                        + "where table_schema = 'public' and table_name = ? and column_name = 'tenant_id'", table))
                        .as("tenant_id on %s", table).containsExactly("tenant_id");
            }
            assertThat(strings(ds, "select indexname from pg_indexes where schemaname = 'public'"))
                    .contains("ux_promo_codes_tenant_code", "ix_fare_configs_tenant_active", "ix_geo_zones_tenant", "ix_promo_code_usages_tenant");
        }
    }

    @Test
    void cityCardAndZoneServiceAreaColumnsExistWithSafeDefaults() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = migrated(pg);

            assertThat(strings(ds, "select column_name from information_schema.columns where table_schema = 'public' "
                    + "and table_name = 'fare_configs' and column_name = 'city_code'")).containsExactly("city_code");
            assertThat(strings(ds, "select column_name from information_schema.columns where table_schema = 'public' "
                    + "and table_name = 'geo_zones' order by column_name"))
                    .contains("zone_type", "pickup_fee", "drop_fee", "vehicle_types", "pickup_allowed", "priority",
                            "queue_enabled", "surge_multiplier", "surge_expires_at", "surge_set_by");
            assertThat(strings(ds, "select indexname from pg_indexes where schemaname = 'public'"))
                    .contains("ix_fare_configs_tenant_city_active", "ix_geo_zones_tenant_city_active");

            exec(ds, "insert into geo_zones (id, name, polygon_coordinates, created_at, updated_at) "
                    + "values ('z', 'n', '[]', now(), now())");
            assertThat(strings(ds, "select zone_type || '|' || pickup_fee || '|' || drop_fee || '|' || pickup_allowed || '|' "
                    + "|| priority || '|' || queue_enabled || '|' || coalesce(surge_multiplier::text, 'none') from geo_zones"))
                    .containsExactly("OTHER|0.00|0.00|true|0|false|none");
        }
    }

    @Test
    void promoCodeIsUniquePerOrganization() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = migrated(pg);
            assertThat(strings(ds, "select conname from pg_constraint where conname = 'promo_codes_code_key'")).isEmpty();

            String sql = "insert into promo_codes (id, code, tenant_id) values (?, ?, ?)";
            exec(ds, sql, "p1", "WELCOME", "org-a");
            exec(ds, sql, "p2", "WELCOME", "org-b");
            exec(ds, sql, "p3", "WELCOME", null);
            assertThatThrownBy(() -> exec(ds, sql, "p4", "WELCOME", "org-a"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ux_promo_codes_tenant_code");
        }
    }
}
