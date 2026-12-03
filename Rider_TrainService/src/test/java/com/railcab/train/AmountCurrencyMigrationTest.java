package com.railcab.train;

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
 * V9 on a real PostgreSQL (embedded binaries, no Docker): rows written before it get INR next to every set amount and
 * nothing next to an unset one, a percentage commission gets no currency, and the checks keep an amount and its currency
 * together from then on.
 */
class AmountCurrencyMigrationTest {

    private static final String BOOKING_COLUMNS = "user_id, irctc_user_login, client_txn_id, train_no, from_stn, to_stn, "
            + "boarding_point, journey_date, j_class, j_quota";
    private static final String BOOKING_VALUES = "'u1', 'login', ?, '12301', 'NDLS', 'HWH', 'NDLS', current_date, '3A', 'GN'";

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

    private static void migrate(DataSource ds, String target) {
        var config = Flyway.configure().dataSource(ds).locations("classpath:db/migration");
        if (target != null) {
            config.target(target);
        }
        config.load().migrate();
    }

    @Test
    void v9AddsACurrencyNextToEveryAmountBackfillsInrAndKeepsTheTwoTogether() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = pg.getPostgresDatabase();
            migrate(ds, "8");
            exec(ds, "insert into train_bookings (" + BOOKING_COLUMNS + ", ticket_fare, total_amount, paid_amount, "
                    + "platform_commission_pct) values (" + BOOKING_VALUES + ", 1000.00, 1100.50, 1100.50, 2.500)", "txn-1");
            exec(ds, "insert into train_cancellations (booking_id, client_txn_id, agent_can_txn_id, psgn_token, refund_amount) "
                    + "select id, 'txn-1', 'can-1', 'YNNNNN', 80.00 from train_bookings where client_txn_id = 'txn-1'");
            exec(ds, "insert into train_class_commissions (class_code, commission_type, commission_value) "
                    + "values ('SL', 'percentage', 2.000), ('3A', 'flat', 25.000), ('2A', 'Percentage', 1.000)");
            exec(ds, "insert into train_daily_stats (stat_day, bookings, revenue, computed_at) values (current_date, 3, 300.50, now())");

            migrate(ds, null);

            assertThat(strings(ds, "select max(version::int)::text from flyway_schema_history where success")).containsExactly("9");
            assertThat(strings(ds, "select table_name || '.' || column_name || ':' || data_type || ':' || character_maximum_length "
                    + "from information_schema.columns where table_schema = 'public' and column_name like '%currency' "
                    + "order by table_name, column_name"))
                    .containsExactly(
                            "train_bookings.agent_service_charge_currency:character varying:3",
                            "train_bookings.catering_charge_currency:character varying:3",
                            "train_bookings.irctc_service_charge_currency:character varying:3",
                            "train_bookings.our_service_charge_currency:character varying:3",
                            "train_bookings.paid_amount_currency:character varying:3",
                            "train_bookings.payment_fee_currency:character varying:3",
                            "train_bookings.payment_fee_gst_currency:character varying:3",
                            "train_bookings.platform_commission_currency:character varying:3",
                            "train_bookings.platform_gst_currency:character varying:3",
                            "train_bookings.refund_amount_currency:character varying:3",
                            "train_bookings.refunded_amount_currency:character varying:3",
                            "train_bookings.ticket_fare_currency:character varying:3",
                            "train_bookings.total_amount_currency:character varying:3",
                            "train_cancellations.cancellation_charges_currency:character varying:3",
                            "train_cancellations.cash_deducted_currency:character varying:3",
                            "train_cancellations.refund_amount_currency:character varying:3",
                            "train_class_commissions.commission_value_currency:character varying:3",
                            "train_daily_stats.revenue_currency:character varying:3");
            assertThat(strings(ds, "select table_name || '.' || column_name from information_schema.columns "
                    + "where table_schema = 'public' and data_type in ('double precision', 'real')")).isEmpty();

            // Backfill: INR where the amount is set, nothing where it is not; the amounts themselves are unchanged.
            assertThat(strings(ds, "select ticket_fare::text || ' ' || ticket_fare_currency || ' ' || total_amount::text || ' ' "
                    + "|| total_amount_currency || ' ' || paid_amount_currency || ' ' || coalesce(catering_charge_currency, '-') "
                    + "|| ' ' || coalesce(refund_amount_currency, '-') from train_bookings"))
                    .containsExactly("1000.00 INR 1100.50 INR INR - -");
            assertThat(strings(ds, "select refund_amount::text || ' ' || refund_amount_currency || ' ' "
                    + "|| coalesce(cancellation_charges_currency, '-') from train_cancellations"))
                    .containsExactly("80.00 INR -");
            assertThat(strings(ds, "select class_code || ' ' || coalesce(commission_value_currency, '-') "
                    + "from train_class_commissions order by class_code"))
                    .containsExactly("2A -", "3A INR", "SL -");
            assertThat(strings(ds, "select revenue::text || ' ' || revenue_currency from train_daily_stats"))
                    .containsExactly("300.50 INR");

            // The checks.
            assertThatThrownBy(() -> exec(ds, "insert into train_bookings (" + BOOKING_COLUMNS + ", total_amount) values ("
                    + BOOKING_VALUES + ", 10.00)", "txn-2"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ck_train_bookings_total_amount_currency");
            assertThatThrownBy(() -> exec(ds, "insert into train_bookings (" + BOOKING_COLUMNS + ", refunded_amount_currency) "
                    + "values (" + BOOKING_VALUES + ", 'INR')", "txn-3"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ck_train_bookings_refunded_amount_currency");
            assertThatThrownBy(() -> exec(ds, "update train_cancellations set cash_deducted = 5.00"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ck_train_cancellations_cash_deducted_currency");
            assertThatThrownBy(() -> exec(ds, "insert into train_class_commissions (class_code, commission_type, commission_value) "
                    + "values ('1A', 'flat', 50.000)"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ck_train_class_commissions_commission_value_currency");
            assertThatThrownBy(() -> exec(ds, "insert into train_class_commissions (class_code, commission_type, commission_value, "
                    + "commission_value_currency) values ('1A', 'percentage', 5.000, 'INR')"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ck_train_class_commissions_commission_value_currency");
            assertThatThrownBy(() -> exec(ds, "insert into train_daily_stats (stat_day, bookings, revenue, revenue_currency, "
                    + "computed_at) values (current_date - 1, 1, 1.00, null, now())"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ck_train_daily_stats_revenue_currency");

            // Valid rows: another currency is kept; a stats row relying on the defaults gets INR.
            exec(ds, "insert into train_bookings (" + BOOKING_COLUMNS + ", total_amount, total_amount_currency) values ("
                    + BOOKING_VALUES + ", 10.00, 'AED')", "txn-4");
            assertThat(strings(ds, "select total_amount_currency from train_bookings where client_txn_id = 'txn-4'"))
                    .containsExactly("AED");
            exec(ds, "insert into train_daily_stats (tenant_key, stat_day, computed_at) values ('org-a', current_date, now())");
            assertThat(strings(ds, "select revenue::text || ' ' || revenue_currency from train_daily_stats where tenant_key = 'org-a'"))
                    .containsExactly("0.00 INR");
        }
    }
}
