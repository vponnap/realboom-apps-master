package com.railcab.reports.datasources.postgres.operation;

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
import com.railcab.reports.datasources.postgres.PostgresConstants;
import com.railcab.reports.datasources.postgres.config.PostgresConnectionFactory;
import com.railcab.reports.datasources.postgres.cursor.PostgresResultCursor;
import com.railcab.reports.datasources.postgres.query.PostgresReportQueryAssembler;
import com.railcab.reports.datasources.postgres.query.PostgresStatement;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * PostgreSQL operations behind the report data source: connection test, table/column discovery, row counts and the
 * streaming report query. Every method returns a {@link CommonResponseObject} (never throws for a source problem) so
 * callers can map it like the Dremio and Mongo sources.
 */
@Slf4j
@Component
@Lazy
@RequiredArgsConstructor
public class PostgresUtil {

    private final PostgresConnectionFactory connectionFactory;
    private final PostgresReportQueryAssembler queryAssembler;

    public CommonResponseObject testConnection(DatabaseConfig config) {
        String corr = correlationId();
        try (Connection connection = connectionFactory.open(config);
                PreparedStatement ps = connection.prepareStatement(PostgresConstants.SQL_TEST);
                ResultSet rs = ps.executeQuery()) {
            rs.next();
            MongoDataResponse data = new MongoDataResponse();
            data.setConnectionActive(true);
            return new CommonResponseObject(true, PostgresConstants.MSG_CONNECTION_OK, data, 200, Instant.now());
        } catch (IllegalArgumentException ex) {
            return new CommonResponseObject(false, ex.getMessage(), null, 400, Instant.now());
        } catch (SQLException ex) {
            log.error("PostgreSQL connection test failed | corr={}", corr, ex);
            return new CommonResponseObject(false, PostgresConstants.MSG_CONNECTION_FAILED + ex.getMessage(), null,
                    500, Instant.now());
        }
    }

    /** Tables and views of the configured schema. */
    public CommonResponseObject fetchTables(DatabaseConfig config) {
        try (Connection connection = connectionFactory.open(config);
                PreparedStatement ps = connection.prepareStatement(PostgresConstants.SQL_LIST_TABLES)) {
            ps.setString(1, connectionFactory.resolveSchema(config));
            List<String> tables = readStrings(ps);
            MongoDataResponse data = new MongoDataResponse();
            data.setCollections(tables);
            return new CommonResponseObject(true, PostgresConstants.MSG_TABLES_OK, data, 200, Instant.now());
        } catch (IllegalArgumentException | SQLException ex) {
            log.error("PostgreSQL table listing failed", ex);
            return new CommonResponseObject(false, PostgresConstants.MSG_FETCH_FAILED + ex.getMessage(), null, 500,
                    Instant.now());
        }
    }

    /** Column names of one table, in table order. */
    public CommonResponseObject fetchColumns(DatabaseConfig config, String table) {
        try (Connection connection = connectionFactory.open(config);
                PreparedStatement ps = connection.prepareStatement(PostgresConstants.SQL_LIST_COLUMNS)) {
            ps.setString(1, connectionFactory.resolveSchema(config));
            ps.setString(2, table);
            List<String> columns = readStrings(ps);
            MongoDataResponse data = new MongoDataResponse();
            data.setFields(columns);
            return new CommonResponseObject(true, PostgresConstants.MSG_COLUMNS_OK, data, 200, Instant.now());
        } catch (IllegalArgumentException | SQLException ex) {
            log.error("PostgreSQL column listing failed | table={}", table, ex);
            return new CommonResponseObject(false, PostgresConstants.MSG_FETCH_FAILED + ex.getMessage(), null, 500,
                    Instant.now());
        }
    }

    /**
     * Fails with HTTP 409 and {@code ROW_COUNT_EXCEEDED} when the report would return more rows than allowed.
     */
    public CommonResponseObject validateRowCount(DatabaseConfig config, String table, ReportSpec spec,
            String merchantId) {
        try {
            long total = countRecords(config, table, spec, merchantId);
            long max = PostgresConstants.MAX_ALLOWED_ROWS;
            log.info("PostgreSQL count validation | table={} | total={} | maxAllowed={}", table, total, max);
            if (total > max) {
                Map<String, Object> response = new HashMap<>();
                response.put(ReportsConstants.KEY_FAILURE_CODE, ReportsConstants.USER_CODE_ROW_COUNT_EXCEEDED);
                response.put(PostgresConstants.KEY_ALLOWED, max);
                response.put(PostgresConstants.KEY_FOUND, total);
                return new CommonResponseObject(false, PostgresConstants.MSG_ROW_LIMIT_EXCEEDED, response, 409,
                        Instant.now());
            }
            return new CommonResponseObject(true, PostgresConstants.MSG_COUNT_VALIDATION_OK, null, 200,
                    Instant.now());
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (SQLException ex) {
            log.error("PostgreSQL COUNT_VALIDATION failed | table={}", table, ex);
            return sourceDown();
        }
    }

    public CommonResponseObject retrieveRowCount(DatabaseConfig config, String table, ReportSpec spec,
            String merchantId) {
        try {
            long total = countRecords(config, table, spec, merchantId);
            Map<String, Object> response = new HashMap<>();
            response.put(PostgresConstants.KEY_FOUND, total);
            return new CommonResponseObject(true, PostgresConstants.MSG_COUNT_OK, response, 200, Instant.now());
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (SQLException ex) {
            log.error("PostgreSQL COUNT_RETRIEVAL failed | table={}", table, ex);
            return sourceDown();
        }
    }

    public long countRecords(DatabaseConfig config, String table, ReportSpec spec, String merchantId)
            throws SQLException {
        requireTable(table);
        PostgresStatement count = queryAssembler.buildCount(connectionFactory.resolveSchema(config), table, spec,
                merchantId);
        try (Connection connection = connectionFactory.open(config);
                PreparedStatement ps = prepare(connection, count);
                ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getLong(PostgresConstants.COUNT_ALIAS) : 0L;
        }
    }

    /**
     * Runs the report query and returns a streaming cursor in {@code responseObject}. The cursor owns the connection
     * and must be closed by the consumer. A bad request (blank table, missing merchant) is a 400, a source problem a
     * 503 with {@code DATA_SOURCE_DOWN}.
     */
    public CommonResponseObject fetchCursor(DatabaseConfig config, ReportSpec spec, String table,
            String merchantId) {
        String corr = correlationId();
        Connection connection = null;
        PreparedStatement ps = null;
        try {
            requireTable(table);
            PostgresStatement select = queryAssembler.buildSelect(connectionFactory.resolveSchema(config), table, spec,
                    merchantId, PostgresConstants.MAX_ROWS);
            log.info("PostgreSQL report query | corr={} | sql={}", corr, select.sql());
            connection = connectionFactory.open(config);
            // pgjdbc only streams (instead of buffering the whole result) with autocommit off and a fetch size.
            connection.setAutoCommit(false);
            ps = prepare(connection, select);
            ps.setFetchSize(PostgresConstants.FETCH_SIZE);
            ps.setQueryTimeout(PostgresConstants.QUERY_TIMEOUT_SECONDS);
            ResultSet rs = ps.executeQuery();
            PostgresResultCursor cursor = new PostgresResultCursor(connection, ps, rs);
            return new CommonResponseObject(true, PostgresConstants.MSG_CURSOR_FETCHED, cursor, 200, Instant.now());
        } catch (IllegalArgumentException ex) {
            closeQuietly(ps);
            closeQuietly(connection);
            log.warn("PostgreSQL cursor request rejected | table={} | reason={}", table, ex.getMessage());
            return new CommonResponseObject(false, ex.getMessage(),
                    Map.of(ReportsConstants.KEY_FAILURE_CODE, ReportsConstants.USER_CODE_GENERATION_ERROR), 400,
                    Instant.now());
        } catch (SQLException ex) {
            closeQuietly(ps);
            closeQuietly(connection);
            log.error("PostgreSQL cursor failed | corr={} | table={}", corr, table, ex);
            return new CommonResponseObject(false, ReportsConstants.USER_MSG_DATA_SOURCE_DOWN,
                    Map.of(ReportsConstants.KEY_FAILURE_CODE, ReportsConstants.USER_CODE_DATA_SOURCE_DOWN,
                            PostgresConstants.KEY_REASON, String.valueOf(ex.getMessage())),
                    503, Instant.now());
        }
    }

    private PreparedStatement prepare(Connection connection, PostgresStatement statement) throws SQLException {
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
            throw new IllegalArgumentException(PostgresConstants.MSG_TABLE_REQUIRED);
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
            log.debug("Ignoring failure while closing PostgreSQL resource", ex);
        }
    }

    private String correlationId() {
        return PostgresConstants.CORRELATION_PREFIX + UUID.randomUUID().toString().substring(0, 8);
    }
}
