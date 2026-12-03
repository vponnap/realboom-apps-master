package com.railcab.reports.datasources.mongo.operation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import javax.net.ssl.SSLContext;

import org.bson.Document;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCursor;
import com.railcab.reports.configuration.database.ConnectionPoolManager;
import com.railcab.reports.constants.EnumHelper.JoinType;
import com.railcab.reports.constants.EnumHelper.OperationsEnum;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.EnumHelper.TlsMode;
import com.railcab.reports.datasources.model.DatabaseConfig;
import com.railcab.reports.datasources.mongo.config.Timeouts;
import com.railcab.reports.datasources.mongo.query.MongoDateFilterBuilder;
import com.railcab.reports.datasources.mongo.query.MongoQueryBuilderEngine;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.generation.storage.file.FileStorageService;
import com.railcab.reports.generation.storage.file.model.FileUploadMetadata;
import com.railcab.reports.generation.storage.s3.S3Service;
import com.railcab.reports.persistence.EmbeddedDatabases;
import com.railcab.reports.setup.reportsconfig.model.JoinConfig;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.reportsconfig.model.SearchFilterRequest;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;

/**
 * Runs the Mongo data-source operations against a real MongoDB (embedded). The connection pool is stubbed to hand out a
 * plain client, because the production client always asks for TLS which the embedded server does not offer.
 */
class MongoUtilTest {

    private static final String DB = "mongo_util_test";

    private static MongoClient client;
    private static String uri;

    private ConnectionPoolManager pool;
    private MongoDateFilterBuilder dateFilterBuilder;
    private MongoQueryBuilderEngine queryEngine;
    private FileStorageService fileStorage;
    private MongoUtil util;

    @BeforeAll
    static void connect() {
        uri = EmbeddedDatabases.mongoUri() + "/" + DB;
        client = MongoClients.create(uri);
        client.getDatabase(DB).drop();
        List<Document> docs = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            docs.add(new Document("_id", "id" + i).append("name", "n" + i).append("mid", "M1").append("created", "2026-01-0" + i)
                    .append("amount", i).append("ref", "r" + i));
        }
        client.getDatabase(DB).getCollection("txns").insertMany(docs);
        client.getDatabase(DB).getCollection("refs").insertMany(List.of(new Document("code", "r1").append("label", "L1"),
                new Document("code", "r2").append("label", "L2")));
    }

    @AfterAll
    static void close() {
        client.getDatabase(DB).drop();
        client.close();
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        pool = mock(ConnectionPoolManager.class);
        when(pool.getOrCreate(anyString(), any(Supplier.class))).thenReturn(client);
        dateFilterBuilder = mock(MongoDateFilterBuilder.class);
        queryEngine = mock(MongoQueryBuilderEngine.class);
        fileStorage = mock(FileStorageService.class);
        when(dateFilterBuilder.build(anyString(), any(), any(ReportSpec.class), any())).thenReturn(List.of());
        util = new MongoUtil(dateFilterBuilder, queryEngine, pool, fileStorage, mock(S3Service.class));
    }

    private DatabaseConfig config(String databaseUri) {
        DatabaseConfig c = new DatabaseConfig();
        c.setDatabaseUri(databaseUri);
        FileUploadMetadata key = new FileUploadMetadata();
        key.setFileName("key.p12");
        FileUploadMetadata cert = new FileUploadMetadata();
        cert.setFileName("ca.pem");
        c.setPemPrivateKey(key);
        c.setPemCertificate(cert);
        return c;
    }

    private static ReportSpec spec() {
        ReportSpec s = new ReportSpec();
        s.setReportCode("RC");
        s.setSourceCollection("txns");
        s.setHeaderColumns(List.of("name", "amount"));
        s.setDateFieldName("created");
        s.setDateFieldType("STRING");
        s.setReportFormat(ReportFormatEnum.CSV);
        return s;
    }

    private static List<Document> drain(MongoCursor<Document> cursor) {
        List<Document> out = new ArrayList<>();
        while (cursor.hasNext()) {
            out.add(cursor.next());
        }
        return out;
    }

    // ------------------------------------------------------------------ cursors

    @Test
    void aSingleCollectionCursorProjectsTheConfiguredColumnsInDateOrder() {
        List<Document> rows = drain(util.getRecordsCursor(client, DB, "txns", spec()));

        assertThat(rows).hasSize(5);
        assertThat(rows.get(0)).containsKeys("name", "amount").doesNotContainKey("mid");
        assertThat(rows.get(0).getString("name")).isEqualTo("n1");
    }

    @Test
    void customFiltersAndTheDateRangeAreCombined() {
        ReportSpec s = spec();
        s.setDateFieldType("DATE");
        s.setFiltersRequired(true);
        SearchFilterRequest filter = new SearchFilterRequest();
        filter.setFieldName("name");
        filter.setFieldValue("n2");
        s.setFilters(List.of(filter));
        when(queryEngine.buildQuery(s.getFilters())).thenReturn(new Document("name", "n2"));
        when(dateFilterBuilder.build(anyString(), any(), any(ReportSpec.class), any()))
                .thenReturn(List.of(new Document("amount", new Document("$gte", 1))));

        List<Document> rows = drain(util.getRecordsCursor(client, DB, "txns", s));

        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).getString("name")).isEqualTo("n2");
    }

    @Test
    void aFilterOnTheDateFieldReplacesTheDefaultDateRange() {
        ReportSpec s = spec();
        s.setDateFieldType("DATE");
        s.setFiltersRequired(true);
        SearchFilterRequest filter = new SearchFilterRequest();
        filter.setFieldName("created");
        filter.setFieldValue("2026-01-03T10:00:00");
        filter.setDateGroup(true);
        s.setFilters(List.of(filter));
        when(queryEngine.buildQuery(any())).thenReturn(null);

        drain(util.getRecordsCursor(client, DB, "txns", s));

        assertThat(filter.getFieldValue()).isEqualTo("2026-01-03");
    }

    @Test
    void fetchingTheEntireCollectionSkipsEveryFilter() {
        ReportSpec s = spec();
        s.setFetchEntireCollection(true);
        s.setDateFieldName(null);

        assertThat(drain(util.getRecordsCursor(client, DB, "txns", s, null))).hasSize(5);
    }

    @Test
    void merchantSpecificReportsNeedAMerchantAndFilterByIt() {
        ReportSpec s = spec();
        s.setMerchantSpecific(true);

        assertThatThrownBy(() -> util.getRecordsCursor(client, DB, "txns", s, " "))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(drain(util.getRecordsCursor(client, DB, "txns", s, " M1 "))).hasSize(5);
        assertThat(drain(util.getRecordsCursor(client, DB, "txns", s, "OTHER"))).isEmpty();
    }

    @Test
    void cursorsRejectIncompleteSpecs() {
        ReportSpec noCollection = spec();
        noCollection.setSourceCollection(null);
        assertThatThrownBy(() -> util.getRecordsCursor(client, DB, "txns", noCollection))
                .isInstanceOf(IllegalArgumentException.class);

        ReportSpec noDate = spec();
        noDate.setDateFieldName(null);
        assertThatThrownBy(() -> util.getRecordsCursor(client, DB, "txns", noDate))
                .isInstanceOf(IllegalArgumentException.class);

        ReportSpec noColumns = spec();
        noColumns.setHeaderColumns(List.of(" "));
        assertThatThrownBy(() -> util.getRecordsCursor(client, DB, "txns", noColumns))
                .isInstanceOf(IllegalArgumentException.class);

        ReportSpec multiMissingDate = spec();
        multiMissingDate.setMultiCollectionDateFieldName(Map.of("other", "created"));
        assertThatThrownBy(() -> util.getRecordsCursor(client, DB, "txns", multiMissingDate))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void multiCollectionSpecsUseThePerCollectionDateFieldAndColumns() {
        ReportSpec s = spec();
        s.setHeaderColumns(null);
        s.setMultiCollectionDateFieldName(Map.of("txns", "created"));
        s.setMultiCollectionHeaderColumns(Map.of("txns", new LinkedHashMap<>(Map.of("name", "Name"))));

        List<Document> rows = drain(util.getRecordsCursor(client, DB, "txns", s));

        assertThat(rows).hasSize(5);
        assertThat(rows.get(0)).containsKey("name").doesNotContainKey("amount");

        ReportSpec noHeaders = spec();
        noHeaders.setHeaderColumns(null);
        noHeaders.setMultiCollectionDateFieldName(Map.of("txns", "created"));
        noHeaders.setMultiCollectionHeaderColumns(Map.of("other", Map.of("a", "A")));
        assertThatThrownBy(() -> util.getRecordsCursor(client, DB, "txns", noHeaders))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("txns");
    }

    @Test
    void customizedHeadersAreUsedWhenThereAreNoPlainHeaders() {
        ReportSpec s = spec();
        s.setHeaderColumns(null);
        s.setCustomizedHeaderColumns(new LinkedHashMap<>(Map.of("name", "Name")));

        assertThat(drain(util.getRecordsCursor(client, DB, "txns", s)).get(0)).containsKey("name");
    }

    @Test
    void relationalReportsJoinCollectionsAndProjectDottedColumnsWithUnderscores() {
        ReportSpec s = new ReportSpec();
        s.setReportCode("REL");
        s.setBaseCollection("txns");
        s.setRelationalJoin(true);
        s.setDateFieldName("created");
        s.setDateFieldType("DATE");
        s.setHeaderColumns(List.of("name", "refs.label"));
        s.setBaseDateFieldName("created");
        JoinConfig join = new JoinConfig();
        join.setFromCollection("refs");
        join.setLocalField("ref");
        join.setForeignField("code");
        join.setAlias("refs");
        join.setJoinType(JoinType.INNER);
        JoinConfig left = new JoinConfig();
        left.setFromCollection("refs");
        left.setAlias("second");
        left.setLocalField("ref");
        left.setForeignField("code");
        left.setJoinType(JoinType.LEFT);
        left.setJoinDateField("code");
        left.setJoinDateFieldType("STRING");
        s.setJoins(List.of(join, left));
        when(dateFilterBuilder.build(anyString(), any(), any(ReportSpec.class), any()))
                .thenReturn(List.of(new Document("amount", new Document("$gte", 1))));

        List<Document> rows = drain(util.getRecordsCursor(client, DB, "txns", s, null));

        assertThat(rows).hasSize(2);
        assertThat(rows.get(0)).containsEntry("refs_label", "L1").containsEntry("name", "n1");
    }

    @Test
    void relationalReportsHonourCustomFiltersMerchantsAndFallbackSortFields() {
        ReportSpec s = new ReportSpec();
        s.setBaseCollection("txns");
        s.setRelationalJoin(true);
        s.setDateFieldName("created");
        s.setDateFieldType("DATE");
        s.setHeaderColumns(List.of("name"));
        s.setFiltersRequired(true);
        SearchFilterRequest filter = new SearchFilterRequest();
        filter.setFieldName("name");
        s.setFilters(List.of(filter));
        s.setMerchantSpecific(true);
        when(queryEngine.buildQuery(any())).thenReturn(new Document("name", "n1"));
        when(dateFilterBuilder.build(anyString(), any(), any(ReportSpec.class), any())).thenReturn(List.of());

        assertThat(drain(util.getRecordsCursor(client, DB, "txns", s, "M1"))).hasSize(1);

        ReportSpec whole = new ReportSpec();
        whole.setBaseCollection("txns");
        whole.setRelationalJoin(true);
        whole.setFetchEntireCollection(true);
        whole.setHeaderColumns(List.of("name"));
        assertThat(drain(util.getRecordsCursor(client, DB, "txns", whole))).hasSize(5);
    }

    // ------------------------------------------------------------------ counting

    @Test
    void countRecordsAppliesTheSameFiltersAsTheCursor() {
        ReportSpec s = spec();
        assertThat(util.countRecords(client, DB, "txns", s)).isEqualTo(5);

        s.setDateFieldType("DATE");
        s.setFiltersRequired(true);
        SearchFilterRequest filter = new SearchFilterRequest();
        filter.setFieldName("name");
        s.setFilters(List.of(filter));
        when(queryEngine.buildQuery(any())).thenReturn(new Document("amount", new Document("$gt", 3)));
        when(dateFilterBuilder.build(anyString(), any(), any(ReportSpec.class), any()))
                .thenReturn(List.of(new Document("amount", new Document("$lt", 5))));
        assertThat(util.countRecords(client, DB, "txns", s, null)).isEqualTo(1);

        s.setMerchantSpecific(true);
        assertThat(util.countRecords(client, DB, "txns", s, "M1")).isEqualTo(1);
        assertThat(util.countRecords(client, DB, "txns", s, "NONE")).isZero();
    }

    // ------------------------------------------------------------------ operations

    @Test
    void testConnectionReportsAHealthyServer() {
        CommonResponseObject response = util.testConnectionAsync(config(uri), OperationsEnum.TEST, "txns", spec(),
                new SystemConfiguration()).join();

        assertThat(response.isSuccess()).isTrue();
        assertThat(response.getStatusCode()).isEqualTo(200);
    }

    @Test
    void testConnectionReportsAnUnreachableServer() {
        when(pool.getOrCreate(anyString(), any(Supplier.class))).thenThrow(new IllegalStateException("down"));

        CommonResponseObject response = util.testConnectionAsync(config(uri), OperationsEnum.TEST, "txns", spec(),
                new SystemConfiguration()).join();

        assertThat(response.isSuccess()).isFalse();
        assertThat(response.getStatusCode()).isEqualTo(500);
    }

    @Test
    void collectionsAndFieldsAreListedThroughTheQueryEngine() {
        when(queryEngine.listCollections(any(), anyString())).thenReturn(List.of("txns", "refs"));
        when(queryEngine.getFields(any(), anyString(), anyString(), org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(List.of("name"));

        CommonResponseObject collections = util.testConnectionAsync(config(uri), OperationsEnum.COLLECTIONS, null, spec(),
                new SystemConfiguration()).join();
        CommonResponseObject fields = util.testConnectionAsync(config(uri), OperationsEnum.FIELDS, "txns", spec(),
                new SystemConfiguration()).join();

        assertThat(collections.isSuccess()).isTrue();
        assertThat(fields.isSuccess()).isTrue();
        assertThat(((com.railcab.reports.datasources.dto.MongoDataResponse) fields.getResponseObject()).getFields())
                .containsExactly("name");
    }

    @Test
    void countValidationPassesBelowTheLimitAndFailsAboveIt() {
        ReportSpec s = spec();
        s.setReportFormat(ReportFormatEnum.PDF);
        SystemConfiguration system = new SystemConfiguration();
        system.setMaxAllowedRowCountForPdf(100L);

        CommonResponseObject ok = util.testConnectionAsync(config(uri), OperationsEnum.COUNT_VALIDATION, "txns", s, system)
                .join();
        assertThat(ok.isSuccess()).isTrue();

        system.setMaxAllowedRowCountForPdf(2L);
        CommonResponseObject tooMany = util.testConnectionAsync(config(uri), OperationsEnum.COUNT_VALIDATION, "txns", s,
                system).join();
        assertThat(tooMany.isSuccess()).isFalse();
        assertThat(tooMany.getStatusCode()).isEqualTo(409);
        assertThat((Map<String, Object>) tooMany.getResponseObject()).containsEntry("allowed", 2L);
    }

    @Test
    void countValidationOfMultiCollectionXlsxReportsSumsCounts() {
        ReportSpec s = spec();
        s.setReportFormat(ReportFormatEnum.XLSX);
        s.setMultiCollection(true);
        s.setSourceCollections(List.of("txns", "txns"));
        s.setMultiCollectionDateFieldName(Map.of("txns", "created"));
        SystemConfiguration system = new SystemConfiguration();
        system.setMaxAllowedRowCountForXLSX(9L);

        assertThat(util.testConnectionAsync(config(uri), OperationsEnum.COUNT_VALIDATION, "txns", s, system).join()
                .getStatusCode()).isEqualTo(409);
        system.setMaxAllowedRowCountForXLSX(10L);
        assertThat(util.testConnectionAsync(config(uri), OperationsEnum.COUNT_VALIDATION, "txns", s, system).join()
                .isSuccess()).isTrue();
    }

    @Test
    void countValidationReportsInfrastructureFailuresAsServiceUnavailable() {
        when(pool.getOrCreate(anyString(), any(Supplier.class))).thenThrow(new IllegalStateException("down"));

        CommonResponseObject response = util.testConnectionAsync(config(uri), OperationsEnum.COUNT_VALIDATION, "txns",
                spec(), new SystemConfiguration()).join();

        assertThat(response.getStatusCode()).isEqualTo(503);
    }

    @Test
    void countRetrievalReturnsTheFoundAndAllowedCounts() {
        SystemConfiguration system = new SystemConfiguration();
        ReportSpec s = spec();
        s.setReportFormat(ReportFormatEnum.XLSX);
        system.setMaxAllowedRowCountForXLSX(50L);

        CommonResponseObject response = util.testConnectionAsync(config(uri), OperationsEnum.COUNT_RETRIEVAL, "txns", s,
                system).join();

        assertThat(response.isSuccess()).isTrue();
        assertThat((Map<String, Object>) response.getResponseObject()).containsEntry("found", 5L)
                .containsEntry("allowed", 50L);

        ReportSpec multi = spec();
        multi.setMultiCollection(true);
        multi.setSourceCollections(List.of("txns"));
        multi.setMultiCollectionDateFieldName(Map.of("txns", "created"));
        assertThat((Map<String, Object>) util.testConnectionAsync(config(uri), OperationsEnum.COUNT_RETRIEVAL, "txns",
                multi, system, "M1").join().getResponseObject()).containsEntry("found", 5L);
    }

    @Test
    void countRetrievalFailuresAreServiceUnavailable() {
        when(pool.getOrCreate(anyString(), any(Supplier.class))).thenThrow(new IllegalStateException("down"));
        assertThat(util.testConnectionAsync(config(uri), OperationsEnum.COUNT_RETRIEVAL, "txns", spec(),
                new SystemConfiguration()).join().getStatusCode()).isEqualTo(503);
    }

    @Test
    @SuppressWarnings("unchecked")
    void dataOperationReturnsACursorOrABadRequestForInvalidSpecs() {
        CommonResponseObject data = util.testConnectionAsync(config(uri), OperationsEnum.DATA, "txns", spec(),
                new SystemConfiguration()).join();
        assertThat(data.isSuccess()).isTrue();
        MongoCursor<Document> cursor = (MongoCursor<Document>) data.getResponseObject();
        assertThat(drain(cursor)).hasSize(5);

        ReportSpec broken = spec();
        broken.setSourceCollection(null);
        CommonResponseObject bad = util.testConnectionAsync(config(uri), OperationsEnum.DATA, "txns", broken,
                new SystemConfiguration()).join();
        assertThat(bad.getStatusCode()).isEqualTo(400);
    }

    @Test
    void dataOperationPropagatesUnexpectedFailuresAsAnErrorResponse() {
        when(pool.getOrCreate(anyString(), any(Supplier.class))).thenThrow(new IllegalStateException("down"));
        CommonResponseObject response = util.testConnectionAsync(config(uri), OperationsEnum.DATA, "txns", spec(),
                new SystemConfiguration()).join();
        assertThat(response.getStatusCode()).isEqualTo(500);
    }

    @Test
    void theConnectionTestNeedsNeitherASpecNorASystemConfigurationButCertificateReferences() {
        CommonResponseObject withoutSpec = util.testConnectionAsync(config(uri), OperationsEnum.TEST, "txns", spec(), null)
                .join();
        assertThat(withoutSpec.isSuccess()).isTrue();

        DatabaseConfig noKeys = new DatabaseConfig();
        noKeys.setDatabaseUri(uri);
        CommonResponseObject broken = util.testConnectionAsync(noKeys, OperationsEnum.TEST, "txns", spec(), null).join();
        assertThat(broken.getStatusCode()).isEqualTo(500);
    }

    @Test
    void presentCertificatesBuildAnSslContextOnlyForTlsUris() {
        when(fileStorage.loadFileAsMultipartFile("key.p12")).thenReturn(new MockMultipartFile("f", "key.p12", null, new byte[] {1}));
        when(fileStorage.loadFileAsMultipartFile("ca.pem")).thenReturn(new MockMultipartFile("f", "ca.pem", null, new byte[] {2}));

        // plain URI: the certificates are loaded but no TLS context is built
        assertThat(util.testConnectionAsync(config(uri), OperationsEnum.TEST, "txns", spec(), null).join().isSuccess())
                .isTrue();
        // TLS URI with unusable certificate bytes: building the context fails and the failure is reported
        CommonResponseObject tls = util.testConnectionAsync(config(uri + "?tls=true"), OperationsEnum.TEST, "txns",
                spec(), null).join();
        assertThat(tls.isSuccess()).isFalse();
        assertThat(tls.getStatusCode()).isEqualTo(500);
    }

    @Test
    void sslContextsAreOnlyBuiltWhenCertificateMaterialIsPresent() throws Exception {
        assertThat(util.buildSslContext(null, new char[0], null)).isNull();
        assertThat(util.buildSslContext(new byte[0], new char[0], new byte[0])).isNull();
        assertThatThrownBy(() -> util.buildSslContext(new byte[] {1, 2}, "pw".toCharArray(), new byte[] {3}))
                .isInstanceOf(Exception.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void theClientFactoryBuildsAClientWithOrWithoutAnSslContext() throws Exception {
        when(pool.getOrCreate(anyString(), any(Supplier.class))).thenAnswer(i -> ((Supplier<Object>) i.getArgument(1)).get());
        Timeouts timeouts = new Timeouts(500, 500, 1000);

        MongoClient plain = util.withClientSmartAsync(uri, null, true, timeouts, TlsMode.REQUIRE, c -> c).join();
        MongoClient secured = util.withClientSmartAsync(uri, SSLContext.getDefault(), false, timeouts, TlsMode.REQUIRE,
                c -> c).join();

        assertThat(plain).isNotNull();
        assertThat(secured).isNotNull();
        plain.close();
        secured.close();
    }
}
