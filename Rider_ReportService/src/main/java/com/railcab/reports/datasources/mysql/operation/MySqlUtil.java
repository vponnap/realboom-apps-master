package com.railcab.reports.datasources.mysql.operation;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.datasources.dto.MongoDataResponse;
import com.railcab.reports.datasources.model.DatabaseConfig;
import com.railcab.reports.datasources.mysql.MySqlConstants;
import com.railcab.reports.datasources.mysql.config.MySqlConnectionFactory;
import com.railcab.reports.datasources.mysql.cursor.MySqlResultCursor;
import com.railcab.reports.datasources.mysql.query.MySqlReportQueryAssembler;
import com.railcab.reports.datasources.mysql.query.MySqlStatement;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * MySQL operations behind the report data source: connection test, table/column discovery, row counts and the
 * streaming report query. Source problems come back as a {@link CommonResponseObject} (never thrown) so callers can
 * map them like the Dremio, Mongo and PostgreSQL sources.
 */
@Slf4j
@Component
@Lazy
@RequiredArgsConstructor
public class MySqlUtil {

    private final MySqlConnectionFactory connectionFactory;
    private final MySqlReportQueryAssembler queryAssembler;

    public CommonResponseObject testConnection(DatabaseConfig config) {
        String corr = correlationId();
        try (Connection connection = connectionFactory.open(config);
                PreparedStatement ps = connection.prepareStatement(MySqlConstants.SQL_TEST);
                ResultSet rs = ps.executeQuery()) {
            rs.next();
            MongoDataResponse data = new MongoDataResponse();
            data.setConnectionActive(true);
            return new CommonResponseObject(true, MySqlConstants.MSG_CONNECTION_OK, data, 200, Instant.now());
        } catch (IllegalArgumentException ex) {
            return new CommonResponseObject(false, ex.getMessage(), null, 400, Instant.now());
        } catch (SQLException ex) {
            log.error("MySQL connection test failed | corr={}", corr, ex);
            return new CommonResponseObject(false, MySqlConstants.MSG_CONNECTION_FAILED + ex.getMessage(), null, 500,
                    Instant.now());
        }
    }

    /** Tables and views of the configured database. */
    public CommonResponseObject fetchTables(DatabaseConfig config) {
        try (Connection connection = connectionFactory.open(config);
                PreparedStatement ps = connection.prepareStatement(MySqlConstants.SQL_LIST_TABLES)) {
            ps.setString(1, connectionFactory.resolveDatabase(config));
            List<String> tables = readStrings(ps);
            MongoDataResponse data = new MongoDataResponse();
            data.setCollections(tables);
            return new CommonResponseObject(true, MySqlConstants.MSG_TABLES_OK, data, 200, Instant.now());
        } catch (IllegalArgumentException | SQLException ex) {
            log.error("MySQL table listing failed", ex);
            return new CommonResponseObject(false, MySqlConstants.MSG_FETCH_FAILED + ex.getMessage(), null, 500,
                    Instant.now());
        }
    }

    /** Column names of one table, in table order. */
    public CommonResponseObject fetchColumns(DatabaseConfig config, String table) {
        try (Connection connection = connectionFactory.open(config);
                PreparedStatement ps = connection.prepareStatement(MySqlConstants.SQL_LIST_COLUMNS)) {
            ps.setString(1, connectionFactory.resolveDatabase(config));
            ps.setString(2, table);
            List<String> columns = readStrings(ps);
            MongoDataResponse data = new MongoDataResponse();
            data.setFields(columns);
            return new CommonResponseObject(true, MySqlConstants.MSG_COLUMNS_OK, data, 200, Instant.now());
        } catch (IllegalArgumentException | SQLException ex) {
            log.error("MySQL column listing failed | table={}", table, ex);
            return new CommonResponseObject(false, MySqlConstants.MSG_FETCH_FAILED + ex.getMessage(), null, 500,
                    Instant.now());
        }
    }

    /** Fails with HTTP 409 and {@code ROW_COUNT_EXCEEDED} when the report would return more rows than allowed. */
    public CommonResponseObject validateRowCount(DatabaseConfig config, String table, ReportSpec spec,
            String merchantId) {
        try {
            long total = countRecords(config, table, spec, merchantId);
            long max = MySqlConstants.MAX_ALLOWED_ROWS;
            log.info("MySQL count validation | table={} | total={} | maxAllowed={}", table, total, max);
            if (total > max) {
                Map<String, Object> response = new HashMap<>();
                response.put(ReportsConstants.KEY_FAILURE_CODE, ReportsConstants.USER_CODE_ROW_COUNT_EXCEEDED);
                response.put(MySqlConstants.KEY_ALLOWED, max);
                response.put(MySqlConstants.KEY_FOUND, total);
                return new CommonResponseObject(false, MySqlConstants.MSG_ROW_LIMIT_EXCEEDED, response, 409,
                        Instant.now());
            }
            return new CommonResponseObject(true, MySqlConstants.MSG_COUNT_VALIDATION_OK, null, 200, Instant.now());
        } catch (SQLException ex) {
            log.error("MySQL COUNT_VALIDATION failed | table={}", table, ex);
            return sourceDown();
        }
    }

    public CommonResponseObject retrieveRowCount(DatabaseConfig config, String table, ReportSpec spec,
            String merchantId) {
        try {
            long total = countRecords(config, table, spec, merchantId);
            Map<String, Object> response = new HashMap<>();
            response.put(MySqlConstants.KEY_FOUND, total);
            return new CommonResponseObject(true, MySqlConstants.MSG_COUNT_OK, response, 200, Instant.now());
        } catch (SQLException ex) {
            log.error("MySQL COUNT_RETRIEVAL failed | table={}", table, ex);
            return sourceDown();
        }
    }

    public long countRecords(DatabaseConfig config, String table, ReportSpec spec, String merchantId)
            throws SQLException {
        requireTable(table);
        MySqlStatement count = queryAssembler.buildCount(connectionFactory.resolveDatabase(config), table, spec,
                merchantId);
        try (Connection connection = connectionFactory.open(config);
                PreparedStatement ps = prepare(connection, count);
                ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getLong(MySqlConstants.COUNT_ALIAS) : 0L;
        }
    }

    /**
     * Runs the report query and returns a streaming cursor in {@code responseObject}. The cursor owns the connection
     * and must be closed by the consumer. A bad request (blank table, missing merchant) is a 400, a source problem a 503
     * with {@code DATA_SOURCE_DOWN}.
     */
    public CommonResponseObject fetchCursor(DatabaseConfig config, ReportSpec spec, String table, String merchantId) {
        String corr = correlationId();
        Connection connection = null;
        PreparedStatement ps = null;
        try {
            requireTable(table);
            MySqlStatement select = queryAssembler.buildSelect(connectionFactory.resolveDatabase(config), table, spec,
                    merchantId, MySqlConstants.MAX_ROWS);
            log.info("MySQL report query | corr={} | sql={}", corr, select.sql());
            connection = connectionFactory.open(config);
            ps = prepare(connection, select);
            // with useCursorFetch=true (set by the connection factory) this streams in batches of FETCH_SIZE rows
            ps.setFetchSize(MySqlConstants.FETCH_SIZE);
            ps.setQueryTimeout(MySqlConstants.QUERY_TIMEOUT_SECONDS);
            ResultSet rs = ps.executeQuery();
            MySqlResultCursor cursor = new MySqlResultCursor(connection, ps, rs);
            return new CommonResponseObject(true, MySqlConstants.MSG_CURSOR_FETCHED, cursor, 200, Instant.now());
        } catch (IllegalArgumentException ex) {
            closeQuietly(ps);
            closeQuietly(connection);
            log.warn("MySQL cursor request rejected | table={} | reason={}", table, ex.getMessage());
            return new CommonResponseObject(false, ex.getMessage(),
                    Map.of(ReportsConstants.KEY_FAILURE_CODE, ReportsConstants.USER_CODE_GENERATION_ERROR), 400,
                    Instant.now());
        } catch (SQLException ex) {
            closeQuietly(ps);
            closeQuietly(connection);
            log.error("MySQL cursor failed | corr={} | table={}", corr, table, ex);
            return new CommonResponseObject(false, ReportsConstants.USER_MSG_DATA_SOURCE_DOWN,
                    Map.of(ReportsConstants.KEY_FAILURE_CODE, ReportsConstants.USER_CODE_DATA_SOURCE_DOWN,
                            MySqlConstants.KEY_REASON, String.valueOf(ex.getMessage())),
                    503, Instant.now());
        }
    }

    private PreparedStatement prepare(Connection connection, MySqlStatement statement) throws SQLException {
        PreparedStatement ps = connection.prepareStatement(statement.sql());
        try {
            List<Object> params = statement.params();
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            return ps;
        } catch (SQLException | RuntimeException ex) {
            ps.close();
            throw ex;
        }
    }

    private List<String> readStrings(PreparedStatement ps) throws SQLException {
        List<String> values = new ArrayList<>();
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                values.add(rs.getString(1));
            }
        }
        return values;
    }

    private void requireTable(String table) {
        if (table == null || table.isBlank()) {
            throw new IllegalArgumentException(MySqlConstants.MSG_TABLE_REQUIRED);
        }
    }

    private CommonResponseObject sourceDown() {
        return new CommonResponseObject(false, ReportsConstants.MSG_DATA_SOURCE_UNAVAILABLE,
                Map.of(ReportsConstants.KEY_FAILURE_CODE, ReportsConstants.USER_CODE_DATA_SOURCE_DOWN), 503,
                Instant.now());
    }

    private void closeQuietly(AutoCloseable resource) {
        if (resource == null) {
            return;
        }
        try {
            resource.close();
        } catch (Exception ex) {
            log.debug("Ignoring failure while closing MySQL resource", ex);
        }
    }

    private String correlationId() {
        return MySqlConstants.CORRELATION_PREFIX + UUID.randomUUID().toString().substring(0, 8);
    }
}
