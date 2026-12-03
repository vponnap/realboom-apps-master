package com.railcab.reports.datasources.mysql.operation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.datasources.dto.MongoDataResponse;
import com.railcab.reports.datasources.model.DatabaseConfig;
import com.railcab.reports.datasources.mysql.MySqlConstants;
import com.railcab.reports.datasources.mysql.config.MySqlConnectionFactory;
import com.railcab.reports.datasources.mysql.cursor.MySqlResultCursor;
import com.railcab.reports.datasources.mysql.query.MySqlQueryBuilderEngine;
import com.railcab.reports.datasources.mysql.query.MySqlReportQueryAssembler;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;

/** JDBC is mocked: there is no embedded MySQL, so SQL text and result handling are asserted instead. */
class MySqlUtilTest {

    private MySqlConnectionFactory factory;
    private MySqlUtil util;
    private Connection connection;
    private PreparedStatement ps;
    private ResultSet rs;
    private DatabaseConfig config;

    @BeforeEach
    void setUp() throws Exception {
        factory = mock(MySqlConnectionFactory.class);
        util = new MySqlUtil(factory, new MySqlReportQueryAssembler(new MySqlQueryBuilderEngine()));
        connection = mock(Connection.class);
        ps = mock(PreparedStatement.class);
        rs = mock(ResultSet.class);
        config = new DatabaseConfig();
        when(factory.open(config)).thenReturn(connection);
        when(factory.resolveDatabase(config)).thenReturn("shop");
        when(connection.prepareStatement(anyString())).thenReturn(ps);
        when(ps.executeQuery()).thenReturn(rs);
    }

    private ReportSpec spec() {
        return new ReportSpec();
    }

    @Test
    void connectionTestSucceeds() {
        CommonResponseObject resp = util.testConnection(config);

        assertThat(resp.isSuccess()).isTrue();
        assertThat(((MongoDataResponse) resp.getResponseObject()).getConnectionActive()).isTrue();
    }

    @Test
    void connectionTestMapsFailures() throws Exception {
        when(factory.open(config)).thenThrow(new SQLException("refused"));
        CommonResponseObject failed = util.testConnection(config);
        assertThat(failed.getStatusCode()).isEqualTo(500);
        assertThat(failed.getMessage()).isEqualTo(MySqlConstants.MSG_CONNECTION_FAILED + "refused");

        org.mockito.Mockito.doThrow(new IllegalArgumentException(MySqlConstants.MSG_URL_INVALID)).when(factory)
                .open(config);
        assertThat(util.testConnection(config).getStatusCode()).isEqualTo(400);
    }

    @Test
    void listsTablesOfTheDatabase() throws Exception {
        when(rs.next()).thenReturn(true, true, false);
        when(rs.getString(1)).thenReturn("orders", "customers");

        CommonResponseObject resp = util.fetchTables(config);

        assertThat(((MongoDataResponse) resp.getResponseObject()).getCollections()).isEqualTo(List.of("orders", "customers"));
        verify(connection).prepareStatement(MySqlConstants.SQL_LIST_TABLES);
        verify(ps).setString(1, "shop");
    }

    @Test
    void listsColumnsOfATable() throws Exception {
        when(rs.next()).thenReturn(true, false);
        when(rs.getString(1)).thenReturn("id");

        CommonResponseObject resp = util.fetchColumns(config, "orders");

        assertThat(((MongoDataResponse) resp.getResponseObject()).getFields()).containsExactly("id");
        verify(ps).setString(1, "shop");
        verify(ps).setString(2, "orders");
    }

    @Test
    void metadataFailuresAreReported() throws Exception {
        when(factory.open(config)).thenThrow(new SQLException("down"));

        assertThat(util.fetchTables(config).isSuccess()).isFalse();
        assertThat(util.fetchColumns(config, "orders").getMessage()).startsWith(MySqlConstants.MSG_FETCH_FAILED);
    }

    @Test
    void countsRowsWithBoundParameters() throws Exception {
        when(rs.next()).thenReturn(true);
        when(rs.getLong("cnt")).thenReturn(7L);
        ReportSpec spec = spec();
        spec.setMerchantSpecific(true);

        assertThat(util.countRecords(config, "orders", spec, "m1")).isEqualTo(7L);

        verify(connection).prepareStatement("SELECT COUNT(1) AS cnt FROM `shop`.`orders` WHERE `MID` = ?");
        verify(ps).setObject(1, "m1");
    }

    @Test
    void anEmptyCountResultIsZero() throws Exception {
        when(rs.next()).thenReturn(false);

        assertThat(util.countRecords(config, "orders", spec(), null)).isZero();
    }

    @Test
    void retrieveRowCountReturnsTheFoundCount() throws Exception {
        when(rs.next()).thenReturn(true);
        when(rs.getLong("cnt")).thenReturn(3L);

        CommonResponseObject resp = util.retrieveRowCount(config, "orders", spec(), null);

        assertThat(((Map<?, ?>) resp.getResponseObject()).get(MySqlConstants.KEY_FOUND)).isEqualTo(3L);
    }

    @Test
    void rowCountValidationPassesAtTheLimitAndConflictsAboveIt() throws Exception {
        when(rs.next()).thenReturn(true);
        when(rs.getLong("cnt")).thenReturn(MySqlConstants.MAX_ALLOWED_ROWS);
        assertThat(util.validateRowCount(config, "orders", spec(), null).isSuccess()).isTrue();

        when(rs.getLong("cnt")).thenReturn(MySqlConstants.MAX_ALLOWED_ROWS + 1);
        CommonResponseObject resp = util.validateRowCount(config, "orders", spec(), null);

        assertThat(resp.getStatusCode()).isEqualTo(409);
        Map<?, ?> body = (Map<?, ?>) resp.getResponseObject();
        assertThat(body.get(ReportsConstants.KEY_FAILURE_CODE)).isEqualTo(ReportsConstants.USER_CODE_ROW_COUNT_EXCEEDED);
        assertThat(body.get(MySqlConstants.KEY_FOUND)).isEqualTo(MySqlConstants.MAX_ALLOWED_ROWS + 1);
    }

    @Test
    void countsReportAnUnavailableSourceAndRejectBadInput() throws Exception {
        when(factory.open(config)).thenThrow(new SQLException("down"));
        assertThat(util.validateRowCount(config, "orders", spec(), null).getStatusCode()).isEqualTo(503);
        assertThat(util.retrieveRowCount(config, "orders", spec(), null).getStatusCode()).isEqualTo(503);

        assertThatThrownBy(() -> util.validateRowCount(config, " ", spec(), null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> util.retrieveRowCount(config, null, spec(), null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void fetchCursorStreamsInBatchesAndNormalisesTypes() throws Exception {
        ResultSetMetaData meta = mock(ResultSetMetaData.class);
        when(rs.getMetaData()).thenReturn(meta);
        when(meta.getColumnCount()).thenReturn(2);
        when(meta.getColumnLabel(1)).thenReturn("id");
        when(meta.getColumnLabel(2)).thenReturn("created");
        when(rs.next()).thenReturn(true, false);
        when(rs.getObject(1)).thenReturn(5);
        when(rs.getObject(2)).thenReturn(Timestamp.valueOf("2025-01-02 03:04:05"));

        CommonResponseObject resp = util.fetchCursor(config, spec(), "orders", null);

        assertThat(resp.isSuccess()).isTrue();
        verify(ps).setFetchSize(MySqlConstants.FETCH_SIZE);
        verify(connection).prepareStatement("SELECT * FROM `shop`.`orders` LIMIT " + MySqlConstants.MAX_ROWS);
        MySqlResultCursor cursor = (MySqlResultCursor) resp.getResponseObject();
        assertThat(cursor.hasNext()).isTrue();
        Map<String, Object> row = cursor.next();
        assertThat(row).containsEntry("id", 5).containsEntry("created", LocalDateTime.of(2025, 1, 2, 3, 4, 5));
        assertThat(cursor.hasNext()).isFalse();
        verify(connection).close(); // closed once the rows ran out
    }

    @Test
    void badRequestsAre400AndCloseNothingOpened() {
        assertThat(util.fetchCursor(config, spec(), " ", null).getStatusCode()).isEqualTo(400);

        ReportSpec merchant = spec();
        merchant.setMerchantSpecific(true);
        CommonResponseObject resp = util.fetchCursor(config, merchant, "orders", null);
        assertThat(resp.getStatusCode()).isEqualTo(400);
        assertThat(((Map<?, ?>) resp.getResponseObject()).get(ReportsConstants.KEY_FAILURE_CODE))
                .isEqualTo(ReportsConstants.USER_CODE_GENERATION_ERROR);
    }

    @Test
    void aSourceFailureIsA503AndTheConnectionIsReleased() throws Exception {
        when(ps.executeQuery()).thenThrow(new SQLException("syntax"));

        CommonResponseObject resp = util.fetchCursor(config, spec(), "orders", null);

        assertThat(resp.getStatusCode()).isEqualTo(503);
        assertThat(((Map<?, ?>) resp.getResponseObject()).get(ReportsConstants.KEY_FAILURE_CODE))
                .isEqualTo(ReportsConstants.USER_CODE_DATA_SOURCE_DOWN);
        verify(ps).close();
        verify(connection).close();
    }

    @Test
    void aFailureOpeningTheConnectionIsA503() throws Exception {
        when(factory.open(config)).thenThrow(new SQLException("refused"));

        assertThat(util.fetchCursor(config, spec(), "orders", null).getStatusCode()).isEqualTo(503);
    }

    @Test
    void parameterBindingFailureClosesTheStatement() throws Exception {
        org.mockito.Mockito.doThrow(new SQLException("bad param")).when(ps).setObject(anyInt(), eq("m1"));
        ReportSpec merchant = spec();
        merchant.setMerchantSpecific(true);

        CommonResponseObject resp = util.fetchCursor(config, merchant, "orders", "m1");

        assertThat(resp.getStatusCode()).isEqualTo(503);
        verify(ps).close();
    }
}
