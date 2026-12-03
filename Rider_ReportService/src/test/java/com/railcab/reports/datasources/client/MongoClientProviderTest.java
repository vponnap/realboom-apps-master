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
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.mongodb.client.MongoCursor;
import com.railcab.reports.constants.EnumHelper.DatabaseProvidersEnum;
import com.railcab.reports.constants.EnumHelper.OperationsEnum;
import com.railcab.reports.datasources.model.DatabaseConfig;
import com.railcab.reports.datasources.mongo.operation.MongoUtil;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;

class MongoClientProviderTest {

    private MongoUtil util;
    private MongoClientProvider provider;
    private SystemConfiguration config;
    private DatabaseConfig dbConfig;

    @BeforeEach
    void setUp() {
        util = mock(MongoUtil.class);
        provider = new MongoClientProvider(util);
        config = new SystemConfiguration();
        dbConfig = new DatabaseConfig();
        config.setDatabaseConfig(dbConfig);
    }

    private static CompletableFuture<CommonResponseObject> done(boolean success, String message, Object body) {
        return CompletableFuture.completedFuture(CommonResponseObject.buildResponse(success, message, body, 200, null));
    }

    private static ReportSpec multi(String... collections) {
        ReportSpec spec = new ReportSpec();
        spec.setMultiCollection(true);
        spec.setSourceCollections(List.of(collections));
        return spec;
    }

    @Test
    void theProviderServesMongo() {
        assertThat(provider.type()).isEqualTo(DatabaseProvidersEnum.MONGO);
    }

    @Test
    void multiCollectionValidationStopsAtTheFirstFailure() {
        when(util.testConnectionAsync(any(), eq(OperationsEnum.COUNT_VALIDATION), eq("a"), any(), any(), any()))
                .thenReturn(done(true, "ok", null));
        when(util.testConnectionAsync(any(), eq(OperationsEnum.COUNT_VALIDATION), eq("b"), any(), any(), any()))
                .thenReturn(done(false, "bad", null));

        CommonResponseObject failed = provider.rowDataValidation(config, multi("a", "b", "c"), null);

        assertThat(failed.isSuccess()).isFalse();
        verify(util, never()).testConnectionAsync(any(), any(), eq("c"), any(), any(), any());
        CommonResponseObject passed = provider.rowDataValidation(config, multi("a"), null);
        assertThat(passed.isSuccess()).isTrue();
    }

    @Test
    void validationErrorsPropagateAndSingleCollectionsAreChecked() {
        when(util.testConnectionAsync(any(), eq(OperationsEnum.COUNT_VALIDATION), eq("a"), any(), any(), any()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("down")));
        assertThatThrownBy(() -> provider.rowDataValidation(config, multi("a"), null))
                .isInstanceOf(CompletionException.class);

        ReportSpec single = new ReportSpec();
        single.setSourceCollection("one");
        when(util.testConnectionAsync(any(), eq(OperationsEnum.COUNT_VALIDATION), eq("one"), any(), any(), any()))
                .thenReturn(done(true, "ok", null));
        assertThat(provider.rowDataValidation(config, single, null).isSuccess()).isTrue();
    }

    @Test
    void rowCountsUseTheFirstCollectionOfAMultiSourceReport() {
        when(util.testConnectionAsync(any(), eq(OperationsEnum.COUNT_RETRIEVAL), eq("a"), any(), any(), any()))
                .thenReturn(done(true, "ok", 5L));
        when(util.testConnectionAsync(any(), eq(OperationsEnum.COUNT_RETRIEVAL), eq("solo"), any(), any(), any()))
                .thenReturn(done(true, "ok", 1L));
        ReportSpec noList = new ReportSpec();
        noList.setMultiCollection(true);
        noList.setSourceCollection("solo");
        noList.setSourceCollections(List.of());

        assertThat(provider.retrieveRowCount(config, multi("a", "b"), null).getResponseObject()).isEqualTo(5L);
        assertThat(provider.retrieveRowCount(config, noList, null).getResponseObject()).isEqualTo(1L);
    }

    @Test
    void merchantSpecificReportsNeedAMerchant() {
        ReportSpec merchant = new ReportSpec();
        merchant.setMerchantSpecific(true);
        merchant.setSourceCollection("c");

        assertThatThrownBy(() -> provider.fetchData(config, merchant, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> provider.retrieveRowCount(config, merchant, " "))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> provider.rowDataValidation(config, merchant, "")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void fetchedCursorsAreWrappedAndBadResponsesFailLoudly() {
        MongoCursor<Document> cursor = mock(MongoCursor.class);
        when(util.testConnectionAsync(any(), eq(OperationsEnum.DATA), eq("c"), any(), any(), any()))
                .thenReturn(done(true, "ok", cursor));
        ReportSpec single = new ReportSpec();
        single.setSourceCollection("c");
        assertThat(provider.fetchData(config, single, null)).isNotNull();

        when(util.testConnectionAsync(any(), eq(OperationsEnum.DATA), eq("c"), any(), any(), any()))
                .thenReturn(CompletableFuture.completedFuture(null));
        assertThatThrownBy(() -> provider.fetchData(config, single, null)).isInstanceOf(IllegalStateException.class);
        when(util.testConnectionAsync(any(), eq(OperationsEnum.DATA), eq("c"), any(), any(), any()))
                .thenReturn(done(false, "denied", null));
        assertThatThrownBy(() -> provider.fetchData(config, single, null)).hasMessage("denied");
        when(util.testConnectionAsync(any(), eq(OperationsEnum.DATA), eq("c"), any(), any(), any()))
                .thenReturn(done(false, null, null));
        assertThatThrownBy(() -> provider.fetchData(config, single, null)).isInstanceOf(IllegalStateException.class);
        when(util.testConnectionAsync(any(), eq(OperationsEnum.DATA), eq("c"), any(), any(), any()))
                .thenReturn(done(true, "ok", "not-a-cursor"));
        assertThatThrownBy(() -> provider.fetchData(config, single, null)).hasMessageContaining("Expected Mongo cursor");
        when(util.testConnectionAsync(any(), eq(OperationsEnum.DATA), eq("c"), any(), any(), any()))
                .thenReturn(done(true, "ok", null));
        assertThatThrownBy(() -> provider.fetchData(config, single, null)).hasMessageContaining("null");
    }

    @Test
    void multiCollectionFetchesOpenOneCursorPerCollection() {
        MongoCursor<Document> cursor = mock(MongoCursor.class);
        when(util.testConnectionAsync(any(), eq(OperationsEnum.DATA), any(), any(), any(), any()))
                .thenReturn(done(true, "ok", cursor));

        assertThat(provider.fetchData(config, multi("a", "b"), null)).isNotNull();
        verify(util).testConnectionAsync(any(), eq(OperationsEnum.DATA), eq("a"), any(), any(), any());
        verify(util).testConnectionAsync(any(), eq(OperationsEnum.DATA), eq("b"), any(), any(), any());
    }

    @Test
    void metadataLookupsDelegateToTheUtility() {
        when(util.testConnectionAsync(any(), eq(OperationsEnum.COLLECTIONS), any(), any(), any()))
                .thenReturn(done(true, "ok", List.of("a")));
        when(util.testConnectionAsync(any(), eq(OperationsEnum.FIELDS), eq("a"), any(), any()))
                .thenReturn(done(true, "ok", List.of("f")));
        when(util.testConnectionAsync(any(), eq(OperationsEnum.TEST), any(), any(), any()))
                .thenReturn(done(true, "ok", null));

        assertThat(provider.fetchCollectionsData(dbConfig, OperationsEnum.COLLECTIONS).getResponseObject())
                .isEqualTo(List.of("a"));
        assertThat(provider.fetchFieldsData(dbConfig, OperationsEnum.FIELDS, "a").getResponseObject())
                .isEqualTo(List.of("f"));
        assertThat(provider.TestData(dbConfig, OperationsEnum.TEST, null, null).isSuccess()).isTrue();
    }
}
