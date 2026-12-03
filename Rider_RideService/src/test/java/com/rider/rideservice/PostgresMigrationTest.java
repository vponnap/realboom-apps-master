package com.rider.rideservice;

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
 * Runs the real Flyway scripts of Rider_RideService on a real PostgreSQL (embedded binaries, no Docker): the whole chain must
 * apply from an empty database, end at the highest script version, and create this round's tenant_id objects.
 */
class PostgresMigrationTest {

    private static final String LATEST = "21";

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
        Flyway.configure().dataSource(ds).locations("classpath:db/migration")
                .configuration(java.util.Map.of("flyway.postgresql.transactional.lock", "false")).load().migrate();
        return ds;
    }

    private static Flyway flyway(DataSource ds, String target) {
        return Flyway.configure().dataSource(ds).locations("classpath:db/migration").target(target)
                .configuration(java.util.Map.of("flyway.postgresql.transactional.lock", "false")).load();
    }

    /** V20: existing amounts are recorded in INR only where they are set; amounts keep their exact NUMERIC type. */
    @Test
    void v20RecordsEveryExistingAmountInInrOnlyWhereTheAmountIsSet() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = pg.getPostgresDatabase();
            flyway(ds, "19").migrate();
            exec(ds, "insert into ride_requests (id, status, estimated_fare, final_fare, discount_amount, cancellation_fee, "
                    + "long_pickup_fee, platform_fee, driver_share, waiting_charge_per_min, waiting_charge) values "
                    + "('full', 'CLOSED', 100.00, 110.00, 5.00, 0.00, 10.00, 11.00, 99.00, 1.5000, 3.00)");
            exec(ds, "insert into ride_requests (id, status, estimated_fare) values ('quote', 'SEARCHING', 80.00)");
            exec(ds, "insert into ride_requests (id, status) values ('none', 'CANCELLED')");
            exec(ds, "insert into trip_history (id, final_fare) values ('h1', 110.00), ('h2', null)");
            exec(ds, "insert into ride_daily_stats (tenant_key, stat_day, revenue, computed_at) "
                    + "values ('org-a', date '2026-11-01', 210.00, now())");

            flyway(ds, "20").migrate();

            String all = "coalesce(estimated_fare_currency, '-') || coalesce(final_fare_currency, '-') "
                    + "|| coalesce(discount_amount_currency, '-') || coalesce(cancellation_fee_currency, '-') "
                    + "|| coalesce(long_pickup_fee_currency, '-') || coalesce(platform_fee_currency, '-') "
                    + "|| coalesce(driver_share_currency, '-') || coalesce(waiting_charge_per_min_currency, '-') "
                    + "|| coalesce(waiting_charge_currency, '-')";
            assertThat(strings(ds, "select id || ':' || " + all + " from ride_requests order by id"))
                    .containsExactly("full:" + "INR".repeat(9), "none:---------", "quote:INR--------");
            assertThat(strings(ds, "select id || ':' || coalesce(final_fare_currency, '-') from trip_history order by id"))
                    .containsExactly("h1:INR", "h2:-");
            assertThat(strings(ds, "select revenue || ' ' || revenue_currency from ride_daily_stats"))
                    .containsExactly("210.00 INR");
            assertThat(strings(ds, "select estimated_fare::text from ride_requests where id = 'full'")).containsExactly("100.00");
            assertThat(strings(ds, "select distinct data_type || ':' || character_maximum_length from information_schema.columns "
                    + "where table_schema = 'public' and column_name like ?", "%\\_currency"))
                    .containsExactly("character varying:3");
        }
    }

    /** V20: a check keeps every amount and its currency together; the stats revenue's default gets a currency too. */
    @Test
    void v20ChecksKeepEveryAmountAndItsCurrencyTogether() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = migrated(pg);
            exec(ds, "insert into ride_requests (id, status, estimated_fare, estimated_fare_currency) "
                    + "values ('r1', 'SEARCHING', 80.00, 'INR')");

            for (String column : List.of("final_fare", "discount_amount", "cancellation_fee", "long_pickup_fee",
                    "platform_fee", "driver_share", "waiting_charge_per_min", "waiting_charge")) {
                assertThatThrownBy(() -> exec(ds, "update ride_requests set " + column + " = 1 where id = 'r1'"))
                        .as(column).hasMessageContaining("ck_ride_requests_" + column + "_currency");
                assertThatThrownBy(() -> exec(ds, "update ride_requests set " + column + "_currency = 'INR' where id = 'r1'"))
                        .as(column + " currency without the amount")
                        .hasMessageContaining("ck_ride_requests_" + column + "_currency");
            }
            assertThatThrownBy(() -> exec(ds, "update ride_requests set estimated_fare_currency = null"))
                    .hasMessageContaining("ck_ride_requests_estimated_fare_currency");
            assertThatThrownBy(() -> exec(ds, "insert into trip_history (id, final_fare) values ('h', 1)"))
                    .hasMessageContaining("ck_trip_history_final_fare_currency");

            exec(ds, "update ride_requests set final_fare = 90, final_fare_currency = 'USD' where id = 'r1'");
            exec(ds, "insert into ride_daily_stats (tenant_key, stat_day, computed_at) values ('', date '2026-11-02', now())");
            assertThat(strings(ds, "select revenue || ' ' || revenue_currency from ride_daily_stats")).containsExactly("0.00 INR");
            assertThatThrownBy(() -> exec(ds, "update ride_daily_stats set revenue_currency = null"))
                    .hasMessageContaining("ck_ride_daily_stats_revenue_currency");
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
            for (String table : List.of("ride_requests", "trip_history", "ride_lifecycle_entries", "sos_alerts")) {
                assertThat(strings(ds, "select column_name from information_schema.columns "
                        + "where table_schema = 'public' and table_name = ? and column_name = 'tenant_id'", table))
                        .as("tenant_id on %s", table).containsExactly("tenant_id");
            }
            assertThat(strings(ds, "select indexname from pg_indexes where schemaname = 'public'"))
                    .contains("idx_ride_requests_tenant_created", "idx_trip_history_tenant", "idx_ride_lifecycle_entries_tenant", "idx_sos_alerts_tenant",
                            "idx_ride_requests_wallet_settlement", "idx_outbox_due", "idx_ride_requests_tenant_city",
                            "idx_ride_requests_tenant_operator");
        }
    }

    @Test
    void theRidesOperatorIsBothColumnsOrNeither() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = migrated(pg);
            assertThat(strings(ds, "select column_name from information_schema.columns where table_schema = 'public' "
                    + "and table_name = 'ride_requests' and column_name like 'operator_%' order by column_name"))
                    .containsExactly("operator_id", "operator_type");

            String insert = "insert into ride_requests (id, customer_id, pickup_lat, pickup_lng, drop_lat, drop_lng, vehicle_type, "
                    + "status, created_at, operator_type, operator_id) values (?, ?, 1, 1, 2, 2, 'AUTO', 'CREATED', now(), ?, ?)";
            // One customer per row: a customer may hold one active ride only.
            exec(ds, insert, "r-org", "c-org", "ORGANIZATION", "org-a");
            exec(ds, insert, "r-fr", "c-fr", "FRANCHISE", "f-1");
            exec(ds, insert, "r-none", "c-none", null, null);
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> exec(ds, insert, "r-bad", "c-bad", "FRANCHISE", null))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ck_ride_requests_operator");
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> exec(ds, insert, "r-bad2", "c-bad2", "PARTNER", "x"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ck_ride_requests_operator");
        }
    }

    /** V12: the ride's city and long-pickup fee, both nullable so older rides stay valid. */
    @Test
    void addsTheCityAndLongPickupFeeColumns() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = migrated(pg);
            assertThat(strings(ds, "select column_name || ':' || data_type || ':' || is_nullable from information_schema.columns "
                    + "where table_schema = 'public' and table_name = 'ride_requests' "
                    + "and column_name in ('city_code', 'long_pickup_fee') order by column_name"))
                    .containsExactly("city_code:character varying:YES", "long_pickup_fee:numeric:YES");
        }
    }

    /**
     * V13: trip location/early-drop columns, the share-link table (hash unique, no token column) and the one-active-ride
     * guards rebuilt with EARLY_DROP_REQUESTED (a second active ride next to one waiting for an early-drop answer is refused).
     */
    @Test
    void addsEarlyDropAndShareLinks_andKeepsEarlyDropInsideTheActiveRideGuards() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = migrated(pg);
            assertThat(strings(ds, "select column_name || ':' || data_type from information_schema.columns "
                    + "where table_schema = 'public' and table_name = 'ride_requests' and column_name in "
                    + "('arrival_distance_meters', 'completion_distance_meters', 'actual_drop_lat', 'actual_drop_lng', "
                    + "'location_override_reason', 'early_drop_requested_at', 'early_drop_expires_at') order by column_name"))
                    .containsExactly("actual_drop_lat:double precision", "actual_drop_lng:double precision",
                            "arrival_distance_meters:integer", "completion_distance_meters:integer",
                            "early_drop_expires_at:timestamp with time zone", "early_drop_requested_at:timestamp with time zone",
                            "location_override_reason:character varying");
            assertThat(strings(ds, "select column_name from information_schema.columns where table_schema = 'public' "
                    + "and table_name = 'ride_share_links' order by column_name"))
                    .containsExactly("created_at", "customer_id", "ended_at", "expires_at", "id", "revoked_at", "ride_id",
                            "tenant_id", "token_hash", "version");
            assertThat(strings(ds, "select indexname from pg_indexes where schemaname = 'public'"))
                    .contains("uq_ride_share_links_token_hash", "idx_ride_share_links_tenant_ride",
                            "idx_ride_requests_early_drop_due", "uq_ride_requests_active_customer", "uq_ride_requests_active_driver");

            String insertLink = "insert into ride_share_links (id, ride_id, customer_id, token_hash, created_at, expires_at) "
                    + "values (?, 'r1', 'c1', 'h', now(), now())";
            exec(ds, insertLink, "l1");
            assertThatThrownBy(() -> exec(ds, insertLink, "l2")).hasMessageContaining("uq_ride_share_links_token_hash");

            String insertRide = "insert into ride_requests (id, customer_id, driver_id, status) values (?, ?, ?, ?)";
            exec(ds, insertRide, "r1", "c1", "d1", "EARLY_DROP_REQUESTED");
            assertThatThrownBy(() -> exec(ds, insertRide, "r2", "c1", null, "CREATED"))
                    .hasMessageContaining("uq_ride_requests_active_customer");
            assertThatThrownBy(() -> exec(ds, insertRide, "r3", "c9", "d1", "DRIVER_ASSIGNED"))
                    .hasMessageContaining("uq_ride_requests_active_driver");
        }
    }

    /** V18: waiting, nearby, voice-call and dispute columns, their indexes, the dispute check and the inbox table. */
    @Test
    void addsWaitingNearbyAndDisputeColumns_andTheInbox() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = migrated(pg);
            assertThat(strings(ds, "select column_name || ':' || data_type from information_schema.columns "
                    + "where table_schema = 'public' and table_name = 'ride_requests' and column_name in "
                    + "('arrived_at_pickup_at', 'free_waiting_minutes', 'waiting_charge_per_min', 'waiting_minutes', "
                    + "'waiting_charge', 'driver_nearby_notified_at', 'waiting_charge_started_notified_at', "
                    + "'early_drop_voice_call_at', 'dispute_status', 'dispute_reason', 'dispute_opened_at', "
                    + "'dispute_resolved_at', 'dispute_resolved_by', 'dispute_note') order by column_name"))
                    .containsExactly("arrived_at_pickup_at:timestamp with time zone",
                            "dispute_note:character varying", "dispute_opened_at:timestamp with time zone",
                            "dispute_reason:character varying", "dispute_resolved_at:timestamp with time zone",
                            "dispute_resolved_by:character varying", "dispute_status:character varying",
                            "driver_nearby_notified_at:timestamp with time zone",
                            "early_drop_voice_call_at:timestamp with time zone", "free_waiting_minutes:integer",
                            "waiting_charge:numeric", "waiting_charge_per_min:numeric",
                            "waiting_charge_started_notified_at:timestamp with time zone", "waiting_minutes:integer");
            assertThat(strings(ds, "select indexname from pg_indexes where schemaname = 'public'"))
                    .contains("idx_ride_requests_tenant_dispute", "idx_ride_requests_waiting_due",
                            "idx_ride_requests_early_drop_call_due", "idx_ride_inbox_events_received");

            exec(ds, "insert into ride_requests (id, status, dispute_status) values ('r1', 'CLOSED', 'OPEN')");
            assertThatThrownBy(() -> exec(ds,
                    "insert into ride_requests (id, status, dispute_status) values ('r2', 'CLOSED', 'MAYBE')"))
                    .hasMessageContaining("ck_ride_requests_dispute_status");

            String inbox = "insert into ride_inbox_events (event_id, topic, received_at) values ('e1', 't', now())";
            exec(ds, inbox);
            assertThatThrownBy(() -> exec(ds, inbox)).hasMessageContaining("ride_inbox_events_pkey");
        }
    }

    /** V19: the search start column and the partial index the no-driver sweep reads. */
    @Test
    void addsTheSearchStartAndItsSweepIndex() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = migrated(pg);
            assertThat(strings(ds, "select column_name || ':' || data_type from information_schema.columns "
                    + "where table_schema = 'public' and table_name = 'ride_requests' and column_name = 'search_started_at'"))
                    .containsExactly("search_started_at:timestamp without time zone");
            assertThat(strings(ds, "select indexname from pg_indexes where schemaname = 'public'"))
                    .contains("idx_ride_requests_searching_started");
        }
    }

    /** Written out as the settlement JPQL renders: both index conditions literal, so a generic plan can use the index. */
    @Test
    void theSettlementQueryCanUseThePartialIndexUnderAGenericPlan() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = migrated(pg);
            try (Connection c = ds.getConnection(); java.sql.Statement st = c.createStatement()) {
                st.execute("set enable_seqscan = off");
                st.execute("set plan_cache_mode = force_generic_plan");
                st.execute("prepare settle (timestamp, timestamp) as select id from ride_requests "
                        + "where status = 'PAYMENT_PENDING' and lower(payment_method) = 'wallet' and created_at >= $1 "
                        + "and (next_settlement_at is null or next_settlement_at <= $2) order by created_at, id limit 50");
                List<String> plan = new ArrayList<>();
                try (ResultSet rs = st.executeQuery("explain execute settle ('2026-01-01', '2026-01-02')")) {
                    while (rs.next()) {
                        plan.add(rs.getString(1));
                    }
                }
                assertThat(String.join("\n", plan)).contains("idx_ride_requests_wallet_settlement");
            }
        }
    }

    /** V21: the direct collection's channel and its Payment-record work queue, read through a partial index. */
    @Test
    void v21StoresTheCollectionChannelAndItsRecordQueue() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = migrated(pg);
            assertThat(strings(ds, "select column_name || ':' || data_type from information_schema.columns where table_schema = 'public' "
                    + "and table_name = 'ride_requests' and column_name in ('collection_channel', 'collection_recorded_at', "
                    + "'collection_record_attempts', 'next_collection_record_at') order by column_name"))
                    .containsExactly("collection_channel:character varying", "collection_record_attempts:integer",
                            "collection_recorded_at:timestamp without time zone",
                            "next_collection_record_at:timestamp without time zone");
            try (Connection c = ds.getConnection(); java.sql.Statement st = c.createStatement()) {
                st.execute("set enable_seqscan = off");
                st.execute("set plan_cache_mode = force_generic_plan");
                st.execute("prepare due (timestamp, timestamp) as select id from ride_requests where collection_channel is not null "
                        + "and collection_recorded_at is null and payment_status = 'COMPLETED' and created_at >= $1 "
                        + "and (next_collection_record_at is null or next_collection_record_at <= $2) order by created_at, id limit 50");
                List<String> plan = new ArrayList<>();
                try (ResultSet rs = st.executeQuery("explain execute due ('2026-01-01', '2026-01-02')")) {
                    while (rs.next()) {
                        plan.add(rs.getString(1));
                    }
                }
                assertThat(String.join("\n", plan)).contains("idx_ride_requests_collection_unrecorded");
            }
        }
    }
}
