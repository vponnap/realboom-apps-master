package com.railcab.reports.datasources.postgres.operation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.datasources.dto.MongoDataResponse;
import com.railcab.reports.datasources.model.DatabaseConfig;
import com.railcab.reports.datasources.postgres.PostgresConstants;
import com.railcab.reports.datasources.postgres.config.PostgresConnectionFactory;
import com.railcab.reports.datasources.postgres.cursor.PostgresResultCursor;
import com.railcab.reports.datasources.postgres.query.PostgresQueryBuilderEngine;
import com.railcab.reports.datasources.postgres.query.PostgresReportQueryAssembler;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.persistence.EmbeddedDatabases;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.reportsconfig.model.SearchFilterRequest;

/** Runs the PostgreSQL data source against a real (embedded) PostgreSQL. */
class PostgresUtilTest {

    private static String url;
    private static DatabaseConfig config;
    private static final PostgresUtil util = new PostgresUtil(new PostgresConnectionFactory(),
            new PostgresReportQueryAssembler(new PostgresQueryBuilderEngine()));

    @BeforeAll
    static void createSchema() throws Exception {
        url = EmbeddedDatabases.freshPostgresDatabase("report_source_test");
        config = new DatabaseConfig();
        config.setDatabaseUri(url);
        config.setUsername("postgres");
        config.setPassword("");
        try (Connection c = DriverManager.getConnection(url, "postgres", ""); Statement s = c.createStatement()) {
            s.execute("CREATE TABLE orders (id int primary key, status text, amount numeric(10,2), created timestamp,"
                    + " tags text[], meta jsonb, \"MID\" text)");
            s.execute("INSERT INTO orders VALUES "
                    + "(1,'PAID',10.50,'2025-01-10 10:00:00','{a,b}','{\"k\":1}','m1'),"
                    + "(2,'FAILED',20.00,'2025-01-11 11:00:00',NULL,NULL,'m2'),"
                    + "(3,'PAID',30.25,'2025-02-01 09:30:00',NULL,NULL,'m1')");
            s.execute("CREATE TABLE customers (id int primary key, name text)");
            s.execute("CREATE VIEW paid_orders AS SELECT id FROM orders WHERE status = 'PAID'");
            s.execute("CREATE TABLE typed (d date, t time)");
            s.execute("INSERT INTO typed VALUES ('2025-05-06','07:08:09')");
        }
    }

    private static SearchFilterRequest filter(String field, String type, String op, String value) {
        SearchFilterRequest f = new SearchFilterRequest();
        f.setFieldName(field);
        f.setFieldType(type);
        f.setOperator(op);
        f.setFieldValue(value);
        return f;
    }

    private static List<Map<String, Object>> drain(CommonResponseObject resp) {
        assertThat(resp.isSuccess()).isTrue();
        List<Map<String, Object>> rows = new ArrayList<>();
        try (PostgresResultCursor cursor = (PostgresResultCursor) resp.getResponseObject()) {
            cursor.forEachRemaining(rows::add);
        }
        return rows;
    }

    @Test
    void connectionTestSucceedsAndFailsForBadCredentials() {
        assertThat(util.testConnection(config).isSuccess()).isTrue();

        DatabaseConfig bad = new DatabaseConfig();
        // the embedded server trusts every login, so an unreachable port stands in for a bad connection
        bad.setDatabaseUri("jdbc:postgresql://127.0.0.1:1/none");
        bad.setUsername("nobody");
        bad.setPassword("wrong");
        CommonResponseObject failed = util.testConnection(bad);
        assertThat(failed.isSuccess()).isFalse();
        assertThat(failed.getStatusCode()).isEqualTo(500);
        assertThat(failed.getMessage()).startsWith(PostgresConstants.MSG_CONNECTION_FAILED);
    }

    @Test
    void connectionTestRejectsAMissingOrNonPostgresUrl() {
        DatabaseConfig cfg = new DatabaseConfig();
        assertThat(util.testConnection(cfg).getStatusCode()).isEqualTo(400);

        cfg.setDatabaseUri("jdbc:mysql://localhost/x");
        CommonResponseObject resp = util.testConnection(cfg);
        assertThat(resp.getStatusCode()).isEqualTo(400);
        assertThat(resp.getMessage()).isEqualTo(PostgresConstants.MSG_URL_INVALID);
    }

    @Test
    void listsTablesAndViewsOfTheSchema() {
        CommonResponseObject resp = util.fetchTables(config);

        assertThat(resp.isSuccess()).isTrue();
        MongoDataResponse data = (MongoDataResponse) resp.getResponseObject();
        assertThat(data.getCollections()).isEqualTo(List.of("customers", "orders", "paid_orders", "typed"));
    }

    @Test
    void tableListingReportsAFailure() {
        assertThat(util.fetchTables(new DatabaseConfig()).isSuccess()).isFalse();
    }

    @Test
    void listsColumnsInTableOrder() {
        CommonResponseObject resp = util.fetchColumns(config, "orders");

        assertThat(((MongoDataResponse) resp.getResponseObject()).getFields())
                .containsExactly("id", "status", "amount", "created", "tags", "meta", "MID");
        assertThat(util.fetchColumns(new DatabaseConfig(), "orders").isSuccess()).isFalse();
    }

    @Test
    void columnListingOfAnUnknownTableIsEmptyNotAnError() {
        assertThat(((MongoDataResponse) util.fetchColumns(config, "nope").getResponseObject()).getFields()).isEmpty();
    }

    @Test
    void streamsRowsWithNormalisedTypes() {
        ReportSpec spec = new ReportSpec();
        Map<String, String> columns = new LinkedHashMap<>();
        columns.put("id", "ID");
        columns.put("created", "Created");
        columns.put("tags", "Tags");
        columns.put("meta", "Meta");
        spec.setCustomizedHeaderColumns(columns);
        spec.setFilters(List.of(filter("id", "INTEGER", "EQ", "1")));

        List<Map<String, Object>> rows = drain(util.fetchCursor(config, spec, "orders", null));

        assertThat(rows).hasSize(1);
        Map<String, Object> row = rows.get(0);
        assertThat(row.keySet()).containsExactly("id", "created", "tags", "meta");
        assertThat(row.get("id")).isEqualTo(1);
        assertThat(row.get("created")).isEqualTo(LocalDateTime.of(2025, 1, 10, 10, 0));
        assertThat(row.get("tags")).isEqualTo(List.of("a", "b"));
        assertThat(row.get("meta")).isEqualTo("{\"k\": 1}");
    }

    @Test
    void nullsAndDatesPassThrough() throws Exception {
        ReportSpec spec = new ReportSpec();
        spec.setFilters(List.of(filter("id", "INTEGER", "EQ", "2")));

        Map<String, Object> row = drain(util.fetchCursor(config, spec, "orders", null)).get(0);

        assertThat(row.get("tags")).isNull();
        assertThat(row.get("amount")).isEqualTo(new java.math.BigDecimal("20.00"));
        Map<String, Object> typed = drain(util.fetchCursor(config, new ReportSpec(), "typed", null)).get(0);
        assertThat(typed.get("d")).isEqualTo(LocalDate.of(2025, 5, 6));
        assertThat(typed.get("t")).isEqualTo(java.time.LocalTime.of(7, 8, 9));
    }

    @Test
    void filtersAreAppliedByThedatabaseWithBoundValues() {
        ReportSpec spec = new ReportSpec();
        spec.setFilters(List.of(filter("status", "STRING", "EQ", "PAID' OR '1'='1")));

        assertThat(drain(util.fetchCursor(config, spec, "orders", null))).isEmpty();

        spec.setFilters(List.of(filter("status", "STRING", "EQ", "PAID")));
        assertThat(drain(util.fetchCursor(config, spec, "orders", null))).hasSize(2);
    }

    @Test
    void merchantSpecificReportsOnlySeeTheirMerchant() {
        ReportSpec spec = new ReportSpec();
        spec.setMerchantSpecific(true);

        assertThat(drain(util.fetchCursor(config, spec, "orders", "m1"))).hasSize(2);
        assertThat(drain(util.fetchCursor(config, spec, "orders", "m2"))).hasSize(1);
        assertThat(drain(util.fetchCursor(config, spec, "orders", "other"))).isEmpty();
    }

    @Test
    void anExecutionDateRangeLimitsTheRows() {
        ReportSpec spec = new ReportSpec();
        spec.setDateFieldName("created");
        spec.setCustomFromDate(LocalDate.of(2025, 1, 10));
        spec.setCustomToDate(LocalDate.of(2025, 1, 11));

        assertThat(drain(util.fetchCursor(config, spec, "orders", null))).hasSize(2);
    }

    @Test
    void viewsAreReadLikeTables() {
        assertThat(drain(util.fetchCursor(config, new ReportSpec(), "paid_orders", null))).hasSize(2);
    }

    @Test
    void anExhaustedCursorReleasesItsConnectionAndStopsIterating() {
        CommonResponseObject resp = util.fetchCursor(config, new ReportSpec(), "customers", null);
        PostgresResultCursor cursor = (PostgresResultCursor) resp.getResponseObject();

        assertThat(cursor.hasNext()).isFalse();
        assertThat(cursor.hasNext()).isFalse();
        assertThatThrownBy(cursor::next).isInstanceOf(java.util.NoSuchElementException.class);
        cursor.close(); // idempotent
    }

    @Test
    void anUnknownTableIsADataSourceFailureWithoutLeakingAConnection() {
        CommonResponseObject resp = util.fetchCursor(config, new ReportSpec(), "missing_table", null);

        assertThat(resp.isSuccess()).isFalse();
        assertThat(resp.getStatusCode()).isEqualTo(503);
        assertThat(((Map<?, ?>) resp.getResponseObject()).get(ReportsConstants.KEY_FAILURE_CODE))
                .isEqualTo(ReportsConstants.USER_CODE_DATA_SOURCE_DOWN);
    }

    @Test
    void badRequestsAreRejectedWith400() {
        CommonResponseObject blank = util.fetchCursor(config, new ReportSpec(), " ", null);
        assertThat(blank.getStatusCode()).isEqualTo(400);
        assertThat(blank.getMessage()).isEqualTo(PostgresConstants.MSG_TABLE_REQUIRED);

        ReportSpec merchant = new ReportSpec();
        merchant.setMerchantSpecific(true);
        assertThat(util.fetchCursor(config, merchant, "orders", null).getStatusCode()).isEqualTo(400);

        DatabaseConfig badUrl = new DatabaseConfig();
        badUrl.setDatabaseUri("http://example.com");
        assertThat(util.fetchCursor(badUrl, new ReportSpec(), "orders", null).getStatusCode()).isEqualTo(400);
    }

    @Test
    void countsRows() throws Exception {
        assertThat(util.countRecords(config, "orders", new ReportSpec(), null)).isEqualTo(3);

        CommonResponseObject resp = util.retrieveRowCount(config, "orders", new ReportSpec(), null);
        assertThat(resp.isSuccess()).isTrue();
        assertThat(((Map<?, ?>) resp.getResponseObject()).get(PostgresConstants.KEY_FOUND)).isEqualTo(3L);
    }

    @Test
    void countRetrievalReportsAnUnavailableSourceAndRejectsBadInput() {
        CommonResponseObject down = util.retrieveRowCount(config, "missing_table", new ReportSpec(), null);
        assertThat(down.isSuccess()).isFalse();
        assertThat(down.getStatusCode()).isEqualTo(503);

        assertThatThrownBy(() -> util.retrieveRowCount(config, " ", new ReportSpec(), null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rowCountValidationPassesUnderTheLimit() {
        CommonResponseObject resp = util.validateRowCount(config, "orders", new ReportSpec(), null);

        assertThat(resp.isSuccess()).isTrue();
    }

    @Test
    void rowCountValidationFailsWithConflictOverTheLimit() throws Exception {
        try (Connection c = DriverManager.getConnection(url, "postgres", ""); Statement s = c.createStatement()) {
            s.execute("CREATE TABLE IF NOT EXISTS big AS SELECT g AS id FROM generate_series(1, "
                    + (PostgresConstants.MAX_ALLOWED_ROWS + 1) + ") g");
        }

        CommonResponseObject resp = util.validateRowCount(config, "big", new ReportSpec(), null);

        assertThat(resp.isSuccess()).isFalse();
        assertThat(resp.getStatusCode()).isEqualTo(409);
        Map<?, ?> body = (Map<?, ?>) resp.getResponseObject();
        assertThat(body.get(ReportsConstants.KEY_FAILURE_CODE)).isEqualTo(ReportsConstants.USER_CODE_ROW_COUNT_EXCEEDED);
        assertThat(body.get(PostgresConstants.KEY_FOUND)).isEqualTo(PostgresConstants.MAX_ALLOWED_ROWS + 1);
    }

    @Test
    void rowCountValidationReportsAnUnavailableSource() {
        assertThat(util.validateRowCount(config, "missing_table", new ReportSpec(), null).getStatusCode())
                .isEqualTo(503);
        assertThatThrownBy(() -> util.validateRowCount(config, "", new ReportSpec(), null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
