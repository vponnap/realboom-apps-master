package com.railcab.reports.datasources.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.reports.constants.EnumHelper.DatabaseProvidersEnum;
import com.railcab.reports.constants.EnumHelper.OperationsEnum;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.datasources.dremio.cursor.DremioResultCursor;
import com.railcab.reports.datasources.dremio.operation.DremioUtil;
import com.railcab.reports.datasources.exception.DataSourceException;
import com.railcab.reports.datasources.model.DatabaseConfig;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;

class DremioClientProviderTest {

    private DremioUtil util;
    private DremioClientProvider provider;
    private SystemConfiguration config;

    @BeforeEach
    void setUp() {
        util = mock(DremioUtil.class);
        provider = new DremioClientProvider(util);
        config = new SystemConfiguration();
        config.setDatabaseConfig(new DatabaseConfig());
    }

    private static CompletableFuture<CommonResponseObject> done(boolean success, String message, Object body) {
        return CompletableFuture.completedFuture(CommonResponseObject.buildResponse(success, message, body, 200, null));
    }

    private static ReportSpec single(String dataset) {
        ReportSpec spec = new ReportSpec();
        spec.setSourceCollection(dataset);
        return spec;
    }

    private static ReportSpec multi(String... datasets) {
        ReportSpec spec = new ReportSpec();
        spec.setMultiCollection(true);
        spec.setSourceCollections(List.of(datasets));
        return spec;
    }

    @Test
    void theProviderServesDremio() {
        assertThat(provider.type()).isEqualTo(DatabaseProvidersEnum.DREMIO);
    }

    @Test
    void fetchedCursorsAreWrapped() {
        DremioResultCursor cursor = mock(DremioResultCursor.class);
        when(util.fetchCursorAsync(any(), any(), any())).thenReturn(done(true, "ok", cursor));

        assertThat(provider.fetchData(config, single("ds"), null)).isNotNull();
    }

    @Test
    void multiDatasetFetchesOpenAnIteratorPerDataset() {
        Iterator<Map<String, Object>> rows = List.<Map<String, Object>>of(Map.of("a", 1)).iterator();
        when(util.fetchCursorAsync(any(), any(), any())).thenReturn(done(true, "ok", rows));

        assertThat(provider.fetchData(config, multi("a", "b"), null)).isNotNull();
        verify(util, org.mockito.Mockito.times(2)).fetchCursorAsync(any(), any(), any());
    }

    @Test
    void failedCursorResponsesCarryTheirDomainCodeAndMessage() {
        ReportSpec spec = single("ds");

        when(util.fetchCursorAsync(any(), any(), any())).thenReturn(CompletableFuture.completedFuture(null));
        assertThatThrownBy(() -> provider.fetchData(config, spec, null)).isInstanceOf(DataSourceException.class)
                .extracting("code").isEqualTo("DATA_SOURCE_DOWN");

        when(util.fetchCursorAsync(any(), any(), any())).thenReturn(done(false, "boom", null));
        assertThatThrownBy(() -> provider.fetchData(config, spec, null)).extracting("code").isEqualTo("DATA_SOURCE_DOWN");

        when(util.fetchCursorAsync(any(), any(), any()))
                .thenReturn(done(false, "bad query", Map.of("failureCode", "QUERY_ERROR")));
        assertThatThrownBy(() -> provider.fetchData(config, spec, null)).hasMessage("bad query")
                .extracting("code").isEqualTo("QUERY_ERROR");

        when(util.fetchCursorAsync(any(), any(), any())).thenReturn(done(false, " ", Map.of("failureCode", "QUERY_ERROR")));
        assertThatThrownBy(() -> provider.fetchData(config, spec, null)).hasMessageContaining("ds");
        when(util.fetchCursorAsync(any(), any(), any())).thenReturn(done(false, null, Map.of("failureCode", "X")));
        assertThatThrownBy(() -> provider.fetchData(config, spec, null)).hasMessageContaining("ds");
        when(util.fetchCursorAsync(any(), any(), any())).thenReturn(done(false, "m", Map.of("failureCode", " ")));
        assertThatThrownBy(() -> provider.fetchData(config, spec, null)).extracting("code").isEqualTo("DATA_SOURCE_DOWN");
        assertThatThrownBy(() -> provider.fetchData(config, multi("a"), null)).isInstanceOf(DataSourceException.class);
    }

    @Test
    void validationRunsPerDatasetAndStopsAtTheFirstFailure() {
        when(util.testConnectionData(any(), eq(OperationsEnum.COUNT_VALIDATION), eq("a"), any(), any()))
                .thenReturn(done(true, "ok", null));
        when(util.testConnectionData(any(), eq(OperationsEnum.COUNT_VALIDATION), eq("b"), any(), any()))
                .thenReturn(done(false, "bad", null));

        assertThat(provider.rowDataValidation(config, multi("a", "b", "c"), null).isSuccess()).isFalse();
        verify(util, never()).testConnectionData(any(), any(), eq("c"), any(), any());
        assertThat(provider.rowDataValidation(config, multi("a"), null).isSuccess()).isTrue();
        assertThat(provider.rowDataValidation(config, single("a"), null).isSuccess()).isTrue();
    }

    @Test
    void validationFailuresPropagate() {
        when(util.testConnectionData(any(), any(), any(), any(), any()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("down")));

        assertThatThrownBy(() -> provider.rowDataValidation(config, single("a"), null))
                .isInstanceOf(CompletionException.class);
        assertThatThrownBy(() -> provider.rowDataValidation(config, multi("a"), null))
                .isInstanceOf(CompletionException.class);
    }

    @Test
    void rowCountsAreSummedAcrossDatasetsWithTheConfiguredLimit() {
        when(util.retrieveRowCount(any(), eq("a"), any(), any())).thenReturn(done(true, "ok", Map.of("found", 5)));
        when(util.retrieveRowCount(any(), eq("b"), any(), any())).thenReturn(done(true, "ok", Map.of("found", 7L)));
        when(util.retrieveRowCount(any(), eq("odd"), any(), any())).thenReturn(done(true, "ok", "unexpected"));
        when(util.retrieveRowCount(any(), eq("nonum"), any(), any())).thenReturn(done(true, "ok", Map.of("found", "x")));
        config.setMaxAllowedRowCountForPdf(100L);

        ReportSpec pdf = multi("a", "b");
        pdf.setReportFormat(ReportFormatEnum.PDF);
        Map<?, ?> total = (Map<?, ?>) provider.retrieveRowCount(config, pdf, null).getResponseObject();
        assertThat(total.get("found")).isEqualTo(12L);
        assertThat(total.get("allowed")).isEqualTo(100L);

        ReportSpec one = single("a");
        assertThat(((Map<?, ?>) provider.retrieveRowCount(config, one, null).getResponseObject()).get("found"))
                .isEqualTo(5L);
        assertThat(((Map<?, ?>) provider.retrieveRowCount(config, single("odd"), null).getResponseObject()).get("found"))
                .isEqualTo(0L);
        assertThat(((Map<?, ?>) provider.retrieveRowCount(config, single("nonum"), null).getResponseObject())
                .get("found")).isEqualTo(0L);
    }

    @Test
    void failedCountsAreReturnedAsIs() {
        when(util.retrieveRowCount(any(), eq("bad"), any(), any())).thenReturn(done(false, "nope", null));
        when(util.retrieveRowCount(any(), eq("null"), any(), any())).thenReturn(CompletableFuture.completedFuture(null));

        assertThat(provider.retrieveRowCount(config, single("bad"), null).isSuccess()).isFalse();
        assertThat(provider.retrieveRowCount(config, single("null"), null)).isNull();
        assertThat(provider.retrieveRowCount(config, multi("bad", "a"), null).isSuccess()).isFalse();
        assertThat(provider.retrieveRowCount(config, multi("null"), null)).isNull();
    }

    @Test
    void merchantSpecificReportsNeedAMerchant() {
        ReportSpec merchant = single("a");
        merchant.setMerchantSpecific(true);

        assertThatThrownBy(() -> provider.fetchData(config, merchant, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> provider.rowDataValidation(config, merchant, " "))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> provider.retrieveRowCount(config, merchant, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void metadataLookupsDelegateToTheUtility() {
        DatabaseConfig db = new DatabaseConfig();
        when(util.testConnectionAsync(any(), eq(OperationsEnum.COLLECTIONS), any(), any()))
                .thenReturn(done(true, "ok", List.of("a")));
        when(util.testConnectionAsync(any(), eq(OperationsEnum.FIELDS), eq("a"), any()))
                .thenReturn(done(true, "ok", List.of("f")));
        when(util.testConnectionAsync(any(), eq(OperationsEnum.TEST), any(), any())).thenReturn(done(true, "ok", null));

        assertThat(provider.fetchCollectionsData(db, OperationsEnum.COLLECTIONS).getResponseObject())
                .isEqualTo(List.of("a"));
        assertThat(provider.fetchFieldsData(db, OperationsEnum.FIELDS, "a").getResponseObject()).isEqualTo(List.of("f"));
        assertThat(provider.TestData(db, OperationsEnum.TEST, null, null).isSuccess()).isTrue();
    }
}
