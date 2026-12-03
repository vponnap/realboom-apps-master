package com.rider.admin.shared.persistence;

import com.rider.admin.driver.model.Driver;
import com.rider.admin.finance.model.Invoice;
import com.rider.admin.shared.money.MoneyProperties;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * V5 on a real PostgreSQL (embedded binaries, no Docker): Admin documents written before it get "<field>Currency": "INR" next
 * to every set amount and nothing next to an absent or null one, the checks keep an amount and its currency together from then
 * on, and the jsonb document store writes the currency itself and reads an amount back as an exact decimal.
 */
class AmountCurrencyMigrationTest {

    private static List<String> strings(DataSource ds, String sql) throws SQLException {
        try (Connection c = ds.getConnection(); PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            List<String> out = new ArrayList<>();
            while (rs.next()) {
                out.add(rs.getString(1));
            }
            return out;
        }
    }

    private static void exec(DataSource ds, String sql) throws SQLException {
        try (Connection c = ds.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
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
    void v5BackfillsInrNextToEverySetAmountAndKeepsAmountAndCurrencyTogether() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = pg.getPostgresDatabase();
            migrate(ds, "4");
            exec(ds, "insert into drivers (id, doc) values "
                    + "('d1', '{\"phoneNumber\":\"+911\",\"totalEarnings\":1250.5}'), "
                    + "('d2', '{\"phoneNumber\":\"+912\"}'), "
                    + "('d3', '{\"phoneNumber\":\"+913\",\"totalEarnings\":null,\"totalEarningsCurrency\":\"USD\"}')");
            exec(ds, "insert into invoices (id, doc) values "
                    + "('i1', '{\"subtotal\":100.10,\"gstAmount\":18.02,\"totalAmount\":118.12}'), "
                    + "('i2', '{\"subtotal\":50,\"totalAmountCurrency\":\"USD\",\"totalAmount\":59}')");
            exec(ds, "insert into payout_items (id, doc) values ('p1', '{\"amount\":0}')");

            migrate(ds, null);

            assertThat(strings(ds, "select max(version::int)::text from flyway_schema_history where success")).containsExactly("5");
            assertThat(strings(ds, "select id || ':' || coalesce(doc ->> 'totalEarningsCurrency', '-') from drivers order by id"))
                    .containsExactly("d1:INR", "d2:-", "d3:-");
            assertThat(strings(ds, "select id || ':' || coalesce(doc ->> 'subtotalCurrency', '-') || ':' "
                    + "|| coalesce(doc ->> 'gstAmountCurrency', '-') || ':' || coalesce(doc ->> 'totalAmountCurrency', '-') "
                    + "from invoices order by id"))
                    .containsExactly("i1:INR:INR:INR", "i2:INR:-:USD");
            assertThat(strings(ds, "select doc ->> 'amountCurrency' from payout_items")).containsExactly("INR");
            assertThat(strings(ds, "select doc ->> 'totalEarnings' from drivers where id = 'd1'")).containsExactly("1250.5");
            assertThat(strings(ds, "select count(*)::text from pg_constraint where conname like 'ck\\_%\\_currency'"))
                    .containsExactly("17");

            assertThatThrownBy(() -> exec(ds, "insert into drivers (id, doc) values ('d4', '{\"phoneNumber\":\"+914\",\"totalEarnings\":5}')"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ck_drivers_totalearnings_currency");
            assertThatThrownBy(() -> exec(ds, "insert into vendors (id, doc) values ('v1', '{\"email\":\"a@b.c\",\"totalEarningsCurrency\":\"INR\"}')"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ck_vendors_totalearnings_currency");
            assertThatThrownBy(() -> exec(ds, "insert into refund_requests (id, doc) values ('r1', '{\"amount\":5,\"amountCurrency\":\"rupee\"}')"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ck_refund_requests_amount_currency");
        }
    }

    @Test
    void theJsonbStoreWritesTheConfiguredCurrencyAndReadsAnOldDocumentAsInr() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = pg.getPostgresDatabase();
            migrate(ds, null);
            MoneyProperties money = new MoneyProperties();
            money.setCurrency("AED");
            JsonDocumentStore store = new JsonDocumentStore(new NamedParameterJdbcTemplate(ds), money);

            Invoice invoice = new Invoice();
            invoice.setId("inv-1");
            invoice.setSubtotalValue(new BigDecimal("100.10"));
            invoice.setTotalAmountValue(new BigDecimal("118.12"));
            store.save(invoice);

            assertThat(strings(ds, "select coalesce(doc ->> 'subtotalCurrency', '-') || ':' || coalesce(doc ->> 'gstAmountCurrency', '-') "
                    + "|| ':' || coalesce(doc ->> 'totalAmountCurrency', '-') from invoices where id = 'inv-1'"))
                    .containsExactly("AED:-:AED");
            Invoice read = store.findById(Invoice.class, "inv-1").orElseThrow();
            assertThat(read.subtotalValue()).isEqualByComparingTo("100.10");
            assertThat(read.getTotalAmountCurrency()).isEqualTo("AED");
            assertThat(read.getGstAmountCurrency()).isNull();

            // A document saved before currencies existed (no constraint applies to absent fields) reads as INR.
            exec(ds, "alter table drivers drop constraint ck_drivers_totalearnings_currency");
            exec(ds, "insert into drivers (id, doc) values ('old', '{\"phoneNumber\":\"+915\",\"totalEarnings\":99.99}')");
            Driver old = store.findById(Driver.class, "old").orElseThrow();
            assertThat(old.totalEarningsValue()).isEqualByComparingTo("99.99");
            assertThat(old.getTotalEarningsCurrency()).isEqualTo("INR");
        }
    }
}
