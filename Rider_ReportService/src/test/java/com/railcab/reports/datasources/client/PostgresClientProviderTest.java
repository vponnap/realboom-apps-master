package com.railcab.reports.datasources.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.reports.constants.EnumHelper.DatabaseProvidersEnum;
import com.railcab.reports.constants.EnumHelper.OperationsEnum;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.datasources.exception.DataSourceException;
import com.railcab.reports.datasources.model.DatabaseConfig;
import com.railcab.reports.datasources.postgres.PostgresConstants;
import com.railcab.reports.datasources.postgres.cursor.PostgresResultCursor;
import com.railcab.reports.datasources.postgres.operation.PostgresUtil;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;

class PostgresClientProviderTest {

    private PostgresUtil util;
    private PostgresClientProvider provider;
    private SystemConfiguration config;
    private DatabaseConfig databaseConfig;

    @BeforeEach
    void setUp() {
        util = mock(PostgresUtil.class);
        provider = new PostgresClientProvider(util);
        databaseConfig = new DatabaseConfig();
        config = new SystemConfiguration();
        config.setDatabaseConfig(databaseConfig);
    }

    private static CommonResponseObject resp(boolean success, String message, Object body) {
        return CommonResponseObject.buildResponse(success, message, body, success ? 200 : 503, null);
    }

    private static ReportSpec single(String table) {
        ReportSpec spec = new ReportSpec();
        spec.setSourceCollection(table);
        return spec;
    }

    private static ReportSpec multi(String... tables) {
        ReportSpec spec = new ReportSpec();
        spec.setMultiCollection(true);
        spec.setSourceCollections(List.of(tables));
        return spec;
    }

    @Test
    void theProviderServesPostgres() {
        assertThat(provider.type()).isEqualTo(DatabaseProvidersEnum.POSTGRES);
    }

    @Test
    void singleTableFetchWrapsTheCursor() {
        PostgresResultCursor cursor = mock(PostgresResultCursor.class);
        ReportSpec spec = single("orders");
        when(util.fetchCursor(databaseConfig, spec, "orders", "m1")).thenReturn(resp(true, "ok", cursor));

        assertThat(provider.fetchData(config, spec, "m1").getSingleIterator()).isSameAs(cursor);
    }

    @Test
    void viewReportsReadTheView() {
        PostgresResultCursor cursor = mock(PostgresResultCursor.class);
        ReportSpec spec = single("orders");
        spec.setView(true);
        spec.setViewName("orders_view");
        when(util.fetchCursor(databaseConfig, spec, "orders_view", null)).thenReturn(resp(true, "ok", cursor));

        assertThat(provider.fetchData(config, spec, null).getSingleIterator()).isSameAs(cursor);
    }

    @Test
    void multiTableFetchOpensACursorPerTable() {
        PostgresResultCursor a = mock(PostgresResultCursor.class);
        PostgresResultCursor b = mock(PostgresResultCursor.class);
        ReportSpec spec = multi("t1", "t2");
        when(util.fetchCursor(databaseConfig, spec, "t1", null)).thenReturn(resp(true, "ok", a));
        when(util.fetchCursor(databaseConfig, spec, "t2", null)).thenReturn(resp(true, "ok", b));

        assertThat(provider.fetchData(config, spec, null).getMultiIterators()).containsEntry("t1", a).containsEntry("t2", b);
    }

    @Test
    void whenALaterTableFailsTheEarlierCursorsAreClosed() {
        PostgresResultCursor a = mock(PostgresResultCursor.class);
        ReportSpec spec = multi("t1", "t2");
        when(util.fetchCursor(databaseConfig, spec, "t1", null)).thenReturn(resp(true, "ok", a));
        when(util.fetchCursor(databaseConfig, spec, "t2", null)).thenReturn(resp(false, "boom", null));

        assertThatThrownBy(() -> provider.fetchData(config, spec, null)).isInstanceOf(DataSourceException.class);
        verify(a).close();
    }

    @Test
    void aNullResponseIsADataSourceOutage() {
        when(util.fetchCursor(any(), any(), any(), any())).thenReturn(null);

        assertThatThrownBy(() -> provider.fetchData(config, single("t"), null)).isInstanceOf(DataSourceException.class)
                .hasMessage(ReportsConstants.USER_MSG_DATA_SOURCE_DOWN);
    }

    @Test
    void failuresCarryTheirCodeAndAUserSafeMessage() {
        when(util.fetchCursor(any(), any(), any(), any())).thenReturn(resp(false, "internal detail",
                Map.of(ReportsConstants.KEY_FAILURE_CODE, ReportsConstants.USER_CODE_DATA_SOURCE_DOWN)));
        assertThatThrownBy(() -> provider.fetchData(config, single("t"), null)).isInstanceOf(DataSourceException.class)
                .hasMessage(ReportsConstants.USER_MSG_DATA_SOURCE_DOWN);

        when(util.fetchCursor(any(), any(), any(), any())).thenReturn(resp(false, "bad request",
                Map.of(ReportsConstants.KEY_FAILURE_CODE, ReportsConstants.USER_CODE_GENERATION_ERROR)));
        assertThatThrownBy(() -> provider.fetchData(config, single("t"), null)).hasMessage("bad request");

        when(util.fetchCursor(any(), any(), any(), any())).thenReturn(resp(false, " ", null));
        assertThatThrownBy(() -> provider.fetchData(config, single("t"), null)).isInstanceOf(DataSourceException.class)
                .hasMessage(ReportsConstants.USER_MSG_DATA_SOURCE_DOWN);

        when(util.fetchCursor(any(), any(), any(), any())).thenReturn(resp(false, " ",
                Map.of(ReportsConstants.KEY_FAILURE_CODE, ReportsConstants.USER_CODE_GENERATION_ERROR)));
        assertThatThrownBy(() -> provider.fetchData(config, single("orders"), null))
                .hasMessage(PostgresConstants.ERR_CURSOR_FETCH_PREFIX + "orders");
    }

    @Test
    void merchantSpecificReportsRequireAMerchant() {
        ReportSpec spec = single("t");
        spec.setMerchantSpecific(true);

        assertThatThrownBy(() -> provider.fetchData(config, spec, " ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> provider.rowDataValidation(config, spec, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> provider.retrieveRowCount(config, spec, null)).isInstanceOf(IllegalArgumentException.class);
        verify(util, never()).fetchCursor(any(), any(), any(), any());
    }

    @Test
    void validationStopsAtTheFirstFailingTable() {
        ReportSpec spec = multi("t1", "t2", "t3");
        CommonResponseObject exceeded = resp(false, "too many", null);
        when(util.validateRowCount(databaseConfig, "t1", spec, null)).thenReturn(resp(true, "ok", null));
        when(util.validateRowCount(databaseConfig, "t2", spec, null)).thenReturn(exceeded);

        assertThat(provider.rowDataValidation(config, spec, null)).isSameAs(exceeded);
        verify(util, never()).validateRowCount(any(), eq("t3"), any(), any());
    }

    @Test
    void validationOfASingleTable() {
        ReportSpec spec = single("orders");
        CommonResponseObject ok = resp(true, "ok", null);
        when(util.validateRowCount(databaseConfig, "orders", spec, null)).thenReturn(ok);

        assertThat(provider.rowDataValidation(config, spec, null)).isSameAs(ok);
    }

    @Test
    void rowCountSumsTheTablesAndReportsTheAllowedLimit() {
        ReportSpec spec = multi("t1", "t2");
        when(util.retrieveRowCount(databaseConfig, "t1", spec, null)).thenReturn(resp(true, "ok", Map.of("found", 3L)));
        when(util.retrieveRowCount(databaseConfig, "t2", spec, null)).thenReturn(resp(true, "ok", Map.of("found", 4)));

        CommonResponseObject result = provider.retrieveRowCount(config, spec, null);

        assertThat(result.isSuccess()).isTrue();
        Map<?, ?> body = (Map<?, ?>) result.getResponseObject();
        assertThat(body.get("found")).isEqualTo(7L);
        assertThat(body.containsKey("allowed")).isTrue();
    }

    @Test
    void rowCountReturnsTheFirstFailure() {
        ReportSpec spec = multi("t1", "t2");
        CommonResponseObject down = resp(false, "down", null);
        when(util.retrieveRowCount(databaseConfig, "t1", spec, null)).thenReturn(down);

        assertThat(provider.retrieveRowCount(config, spec, null)).isSameAs(down);
        verify(util, never()).retrieveRowCount(any(), eq("t2"), any(), any());
    }

    @Test
    void anUnreadableCountBodyCountsAsZero() {
        ReportSpec spec = single("t");
        when(util.retrieveRowCount(databaseConfig, "t", spec, null)).thenReturn(resp(true, "ok", "not-a-map"));

        assertThat(((Map<?, ?>) provider.retrieveRowCount(config, spec, null).getResponseObject()).get("found"))
                .isEqualTo(0L);
    }

    @Test
    void metadataAndConnectionTestDelegateToTheUtil() {
        CommonResponseObject tables = resp(true, "t", null);
        CommonResponseObject columns = resp(true, "c", null);
        CommonResponseObject test = resp(true, "x", null);
        when(util.fetchTables(databaseConfig)).thenReturn(tables);
        when(util.fetchColumns(databaseConfig, "orders")).thenReturn(columns);
        when(util.testConnection(databaseConfig)).thenReturn(test);

        assertThat(provider.fetchCollectionsData(databaseConfig, OperationsEnum.COLLECTIONS)).isSameAs(tables);
        assertThat(provider.fetchFieldsData(databaseConfig, OperationsEnum.FIELDS, "orders")).isSameAs(columns);
        assertThat(provider.TestData(databaseConfig, OperationsEnum.TEST, null, null)).isSameAs(test);
    }
}
