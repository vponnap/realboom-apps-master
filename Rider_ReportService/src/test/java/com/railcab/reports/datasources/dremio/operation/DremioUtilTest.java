package com.railcab.reports.datasources.dremio.operation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.arrow.flight.CallOption;
import org.apache.arrow.flight.FlightClient;
import org.apache.arrow.flight.FlightEndpoint;
import org.apache.arrow.flight.FlightInfo;
import org.apache.arrow.flight.FlightStream;
import org.apache.arrow.flight.Ticket;
import org.apache.arrow.flight.sql.FlightSqlClient;
import org.apache.arrow.memory.BufferAllocator;
import org.apache.arrow.memory.RootAllocator;
import org.apache.arrow.vector.BigIntVector;
import org.apache.arrow.vector.VarCharVector;
import org.apache.arrow.vector.VectorSchemaRoot;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.reports.constants.EnumHelper.JoinType;
import com.railcab.reports.constants.EnumHelper.OperationsEnum;
import com.railcab.reports.constants.EnumHelper.ReportFrequencyEnum;
import com.railcab.reports.datasources.dremio.catalog.DremioAuthClient;
import com.railcab.reports.datasources.dremio.catalog.DremioCatalogClient;
import com.railcab.reports.datasources.dremio.config.DremioFlightConnectionFactory;
import com.railcab.reports.datasources.dremio.config.DremioFlightContext;
import com.railcab.reports.datasources.dremio.cursor.DremioResultCursor;
import com.railcab.reports.datasources.dremio.query.DremioQueryBuilderEngine;
import com.railcab.reports.datasources.dto.MongoDataResponse;
import com.railcab.reports.datasources.model.DatabaseConfig;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.setup.reportsconfig.model.JoinConfig;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.reportsconfig.model.SearchFilterRequest;

class DremioUtilTest {

    private BufferAllocator allocator;
    private FlightSqlClient sql;
    private FlightClient flightClient;
    private DremioFlightContext ctx;
    private DremioQueryBuilderEngine queryBuilder;
    private DremioFlightConnectionFactory factory;
    private DremioAuthClient authClient;
    private DremioCatalogClient catalogClient;
    private DremioUtil util;
    private final List<String> executed = new ArrayList<>();

    @BeforeEach
    void setUp() throws Exception {
        allocator = new RootAllocator();
        sql = mock(FlightSqlClient.class);
        flightClient = mock(FlightClient.class);
        ctx = new DremioFlightContext(flightClient, sql, mock(CallOption.class));
        queryBuilder = mock(DremioQueryBuilderEngine.class);
        factory = mock(DremioFlightConnectionFactory.class);
        authClient = mock(DremioAuthClient.class);
        catalogClient = mock(DremioCatalogClient.class);
        when(factory.create(any(DatabaseConfig.class))).thenReturn(ctx);
        when(queryBuilder.buildWhereClause(any())).thenReturn("");
        util = new DremioUtil(queryBuilder, factory, authClient, catalogClient);
        util.dremioUiPort = "9047";
    }

    @AfterEach
    void tearDown() {
        roots.forEach(VectorSchemaRoot::close);
        allocator.close();
    }

    private final List<VectorSchemaRoot> roots = new ArrayList<>();

    private VectorSchemaRoot emptyRoot() {
        BigIntVector cnt = new BigIntVector("cnt", allocator);
        cnt.allocateNew(1);
        cnt.setValueCount(0);
        VectorSchemaRoot root = new VectorSchemaRoot(List.of(cnt));
        roots.add(root);
        return root;
    }

    private static DatabaseConfig config() {
        DatabaseConfig c = new DatabaseConfig();
        c.setCatalogName("cat");
        c.setSource("src");
        c.setDremioDatabaseUri("jdbc:arrow-flight-sql://dremio.example:32010/");
        c.setUsername("u");
        c.setPassword("p");
        return c;
    }

    private static ReportSpec spec() {
        ReportSpec s = new ReportSpec();
        s.setReportCode("RC");
        s.setSourceCollection("txns");
        s.setBaseCollection("txns");
        return s;
    }

    /** Makes every SQL statement return one batch with the given rows ("cnt" column) and records the statement. */
    private void sqlReturnsCount(long count) {
        when(sql.execute(anyString(), any(CallOption[].class))).thenAnswer(i -> {
            executed.add(i.getArgument(0));
            return flightInfo();
        });
        when(sql.getStream(any(Ticket.class), any(CallOption[].class))).thenAnswer(i -> {
            BigIntVector cnt = new BigIntVector("cnt", allocator);
            cnt.allocateNew(1);
            cnt.setSafe(0, count);
            cnt.setValueCount(1);
            VarCharVector text = new VarCharVector("name", allocator);
            text.allocateNew(1);
            text.setNull(0);
            text.setValueCount(1);
            VectorSchemaRoot root = new VectorSchemaRoot(List.of(cnt, text));
            root.setRowCount(1);
            roots.add(root);
            FlightStream stream = mock(FlightStream.class);
            when(stream.getRoot()).thenReturn(root);
            when(stream.next()).thenReturn(true, false);
            return stream;
        });
    }

    private FlightInfo flightInfo() {
        FlightInfo info = mock(FlightInfo.class);
        FlightEndpoint endpoint = mock(FlightEndpoint.class);
        when(endpoint.getTicket()).thenReturn(new Ticket(new byte[] {1}));
        when(info.getEndpoints()).thenReturn(List.of(endpoint));
        return info;
    }

    // ------------------------------------------------------------------ test connection

    @Test
    void unsupportedOperationsAreRejectedAndConnectionErrorsAre500() throws Exception {
        CommonResponseObject unsupported = util.testConnectionAsync(config(), OperationsEnum.DATA, "txns", spec()).join();
        assertThat(unsupported.getStatusCode()).isEqualTo(400);

        when(factory.create(any(DatabaseConfig.class))).thenThrow(new IllegalStateException("flight down"));
        CommonResponseObject failed = util.testConnectionAsync(config(), OperationsEnum.COLLECTIONS, null, spec()).join();
        assertThat(failed.getStatusCode()).isEqualTo(500);
        assertThat(failed.getMessage()).isEqualTo("flight down");
    }

    @Test
    void collectionsAndFieldsComeFromTheCatalog() {
        when(authClient.login(eq("http://dremio.example:9047"), eq("u"), eq("p"))).thenReturn("token");
        when(catalogClient.getFolders("http://dremio.example:9047", "token", "cat", "src")).thenReturn(List.of("a", "b"));
        when(catalogClient.fetchDatasetColumnsWithoutQuery("http://dremio.example:9047", "token", "cat", "src", "txns"))
                .thenReturn(List.of("id", "amount"));

        CommonResponseObject folders = util.testConnectionAsync(config(), OperationsEnum.COLLECTIONS, null, spec()).join();
        CommonResponseObject columns = util.testConnectionAsync(config(), OperationsEnum.FIELDS, "txns", spec()).join();

        assertThat(((MongoDataResponse) folders.getResponseObject()).getCollections()).isEqualTo(List.of("a", "b"));
        assertThat(((MongoDataResponse) columns.getResponseObject()).getFields()).containsExactly("id", "amount");
    }

    @Test
    void catalogFailuresBecomeErrorResponses() {
        when(authClient.login(anyString(), anyString(), anyString())).thenThrow(new IllegalStateException("login failed"));

        CommonResponseObject folders = util.fetchFolders(config());
        CommonResponseObject columns = util.fetchColumns(config(), "txns");

        assertThat(folders.isSuccess()).isFalse();
        assertThat(folders.getMessage()).contains("login failed");
        assertThat(columns.getStatusCode()).isEqualTo(500);
    }

    @Test
    void theConnectionProbeFailsCleanlyWhenTheServerIsUnreachable() {
        DatabaseConfig unreachable = config();
        unreachable.setDremioDatabaseUri("jdbc:arrow-flight-sql://127.0.0.1:1/");

        CommonResponseObject response = util.Test(unreachable);

        assertThat(response.isSuccess()).isFalse();
        assertThat(response.getStatusCode()).isEqualTo(500);
        assertThat(util.testConnectionAsync(unreachable, OperationsEnum.TEST, null, spec()).join().isSuccess()).isFalse();

        DatabaseConfig tls = config();
        tls.setDremioDatabaseUri("jdbc:arrow-flight-sql://127.0.0.1:443/");
        assertThat(util.Test(tls).isSuccess()).isFalse();
    }

    @Test
    void countValidationComparesTheRowCountWithTheFixedLimit() {
        sqlReturnsCount(10);
        assertThat(util.testConnectionAsync(config(), OperationsEnum.COUNT_VALIDATION, "txns", spec()).join().isSuccess())
                .isTrue();

        sqlReturnsCount(60_000);
        CommonResponseObject exceeded = util.testConnectionAsync(config(), OperationsEnum.COUNT_VALIDATION, "txns", spec())
                .join();
        assertThat(exceeded.getStatusCode()).isEqualTo(409);
        assertThat((Map<String, Object>) exceeded.getResponseObject()).containsEntry("found", 60_000L);

        when(sql.execute(anyString(), any(CallOption[].class))).thenThrow(new IllegalStateException("sql down"));
        assertThat(util.testConnectionAsync(config(), OperationsEnum.COUNT_VALIDATION, "txns", spec()).join()
                .getStatusCode()).isEqualTo(503);
    }

    // ------------------------------------------------------------------ data

    @Test
    void theDataProbeReportsSuccessWhenRowsExistAndNoContentOtherwise() {
        sqlReturnsCount(1);
        CommonResponseObject data = util.testConnectionData(config(), OperationsEnum.DATA, "txns", spec(), null).join();
        assertThat(data.getStatusCode()).isEqualTo(200);

        when(sql.getStream(any(Ticket.class), any(CallOption[].class))).thenAnswer(i -> {
            VectorSchemaRoot root = emptyRoot();
            FlightStream stream = mock(FlightStream.class);
            when(stream.getRoot()).thenReturn(root);
            when(stream.next()).thenReturn(false);
            return stream;
        });
        assertThat(util.testConnectionData(config(), OperationsEnum.DATA, "txns", spec(), null).join().getStatusCode())
                .isEqualTo(204);
    }

    @Test
    void theDataProbeHandlesCountValidationUnsupportedOperationsAndFailures() {
        sqlReturnsCount(10);
        assertThat(util.testConnectionData(config(), OperationsEnum.COUNT_VALIDATION, "txns", spec(), null).join()
                .isSuccess()).isTrue();
        assertThat(util.testConnectionData(config(), OperationsEnum.FIELDS, "txns", spec(), null).join().getStatusCode())
                .isEqualTo(400);

        sqlReturnsCount(60_000);
        assertThat(util.testConnectionData(config(), OperationsEnum.COUNT_VALIDATION, "txns", spec(), null).join()
                .getStatusCode()).isEqualTo(409);

        when(sql.execute(anyString(), any(CallOption[].class))).thenThrow(new IllegalStateException("sql down"));
        assertThat(util.testConnectionData(config(), OperationsEnum.COUNT_VALIDATION, "txns", spec(), null).join()
                .getStatusCode()).isEqualTo(503);
        assertThat(util.testConnectionData(config(), OperationsEnum.DATA, "txns", spec(), null).join().getStatusCode())
                .isEqualTo(500);
    }

    @Test
    void rowCountRetrievalReturnsTheFoundCount() {
        sqlReturnsCount(42);

        CommonResponseObject response = util.retrieveRowCount(config(), "txns", spec(), null).join();

        assertThat((Map<String, Object>) response.getResponseObject()).containsEntry("found", 42L);
        assertThat(executed.get(0)).startsWith("SELECT COUNT(1) AS cnt FROM \"cat\".\"src\".\"txns\"");

        when(sql.execute(anyString(), any(CallOption[].class))).thenThrow(new IllegalStateException("down"));
        assertThat(util.retrieveRowCount(config(), "txns", spec(), null).join().getStatusCode()).isEqualTo(503);
    }

    @Test
    void countSqlCombinesFrequencyUserFilterAndMerchantConditions() throws Exception {
        sqlReturnsCount(3);
        ReportSpec s = spec();
        s.setReportFrequency(ReportFrequencyEnum.DAILY);
        s.setDateFieldName("created");
        s.setMerchantSpecific(true);
        when(queryBuilder.buildWhereClause(any())).thenReturn("WHERE status = 'OK'");

        assertThat(util.countRecords(config(), ctx, "txns", s, " M'1 ")).isEqualTo(3);

        assertThat(executed.get(0)).contains("(\"created\" >= CURRENT_DATE - INTERVAL '1' DAY AND \"created\" < CURRENT_DATE)")
                .contains("status = 'OK'").contains("\"MID\" = 'M''1'");
        assertThatThrownBy(() -> util.countRecords(config(), ctx, "txns", s, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(util.countRecords(config(), ctx, "txns", null)).isEqualTo(3);
    }

    @Test
    void frequencyClausesCoverEveryFrequencyAndAreSkippedWhenAFilterTargetsTheDateField() throws Exception {
        sqlReturnsCount(1);
        ReportSpec s = spec();
        s.setDateFieldName("created");
        for (ReportFrequencyEnum f : List.of(ReportFrequencyEnum.WEEKLY, ReportFrequencyEnum.MONTHLY,
                ReportFrequencyEnum.CUSTOM)) {
            s.setReportFrequency(f);
            util.countRecords(config(), ctx, "txns", s);
        }
        assertThat(executed.get(0)).contains("DATE_TRUNC('WEEK'");
        assertThat(executed.get(1)).contains("DATE_TRUNC('MONTH'");
        assertThat(executed.get(2)).doesNotContain("WHERE");

        SearchFilterRequest dateFilter = new SearchFilterRequest();
        dateFilter.setFieldName("\"created\"");
        s.setReportFrequency(ReportFrequencyEnum.DAILY);
        s.setFilters(List.of(dateFilter));
        executed.clear();
        util.countRecords(config(), ctx, "txns", s);
        assertThat(executed.get(0)).doesNotContain("CURRENT_DATE");

        s.setDateFieldName(" ");
        util.countRecords(config(), ctx, "txns", s);
        s.setReportFrequency(null);
        util.countRecords(config(), ctx, "txns", s);
    }

    @Test
    void theThreeArgumentCountUsesTheOldWhereClauseRules() throws Exception {
        sqlReturnsCount(7);
        ReportSpec s = spec();
        s.setReportFrequency(ReportFrequencyEnum.DAILY);
        s.setDateFieldName("created");
        when(queryBuilder.buildWhereClause(any())).thenReturn("WHERE a = 1");
        DatabaseConfig data = config();

        assertThat(util.countRecords(config(), ctx, data, "txns", s)).isEqualTo(7);
        assertThat(executed.get(0)).contains("WHERE (\"created\"").contains("AND  a = 1");

        when(queryBuilder.buildWhereClause(any())).thenReturn("");
        util.countRecords(config(), ctx, data, "txns", s);
        assertThat(executed.get(1)).contains("WHERE \"created\" >=");

        s.setReportFrequency(null);
        when(queryBuilder.buildWhereClause(any())).thenReturn("WHERE b = 2");
        util.countRecords(config(), ctx, data, "txns", s);
        assertThat(executed.get(2)).contains("WHERE b = 2");
    }

    @Test
    void anEmptyCountResultCountsAsZero() throws Exception {
        when(sql.execute(anyString(), any(CallOption[].class))).thenAnswer(i -> flightInfo());
        when(sql.getStream(any(Ticket.class), any(CallOption[].class))).thenAnswer(i -> {
            VectorSchemaRoot root = emptyRoot();
            FlightStream stream = mock(FlightStream.class);
            when(stream.getRoot()).thenReturn(root);
            when(stream.next()).thenReturn(false);
            return stream;
        });

        assertThat(util.countRecords(config(), ctx, "txns", spec())).isZero();
    }

    // ------------------------------------------------------------------ cursor

    @Test
    void theCursorQueryProjectsCustomHeadersAndJoinsCollections() {
        sqlReturnsCount(1);
        ReportSpec s = spec();
        s.setReportFrequency(ReportFrequencyEnum.DAILY);
        s.setDateFieldName("created");
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("id", "Id");
        headers.put("refs.label", "Label");
        headers.put("refs2.x", "X");
        s.setCustomizedHeaderColumns(headers);
        JoinConfig inner = new JoinConfig();
        inner.setFromCollection("refs");
        inner.setLocalField("ref");
        inner.setForeignField("code");
        inner.setJoinType(JoinType.INNER);
        JoinConfig left = new JoinConfig();
        left.setFromCollection("others");
        left.setAlias("o");
        left.setLocalField("o");
        left.setForeignField("id");
        left.setJoinDateField("odate");
        s.setJoins(List.of(inner, left));
        s.setMerchantSpecific(true);
        when(queryBuilder.buildWhereClause(any())).thenReturn("WHERE a = 1");

        CommonResponseObject response = util.fetchCursorAsync(config(), s, "M1").join();

        assertThat(response.isSuccess()).isTrue();
        String statement = executed.get(0);
        assertThat(statement).contains("INNER JOIN refs refs ON txns.ref = refs.code").contains("LEFT JOIN others o")
                .contains("\"MID\" = 'M1'").contains("\"refs_label\" AS \"refs_label\"").contains("\"id\" AS \"id\"");
        DremioResultCursor cursor = (DremioResultCursor) response.getResponseObject();
        assertThat(cursor.hasNext()).isTrue();
        assertThat(cursor.next()).containsEntry("cnt", 1L);
        assertThat(cursor.hasNext()).isFalse();
        cursor.close();
    }

    @Test
    void theCursorUsesTheViewNameAndDefaultsToAllColumns() {
        sqlReturnsCount(1);
        ReportSpec s = spec();
        s.setView(true);
        s.setViewName("my_view");

        CommonResponseObject response = util.fetchCursorAsync(config(), s, null).join();

        assertThat(response.isSuccess()).isTrue();
        assertThat(executed.get(0)).contains("SELECT * FROM \"cat\".\"src\".\"my_view\"");
    }

    @Test
    void cursorFailuresAreTranslatedByType() throws Exception {
        ReportSpec merchantSpec = spec();
        merchantSpec.setMerchantSpecific(true);
        sqlReturnsCount(1);

        org.mockito.Mockito.doThrow(new IllegalArgumentException("bad spec")).when(sql)
                .execute(anyString(), any(CallOption[].class));
        CommonResponseObject rejected = util.fetchCursorAsync(config(), spec(), null).join();
        assertThat(rejected.getStatusCode()).isEqualTo(400);

        org.mockito.Mockito.doThrow(new IllegalStateException("sql down")).when(sql)
                .execute(anyString(), any(CallOption[].class));
        CommonResponseObject down = util.fetchCursorAsync(config(), spec(), null).join();
        assertThat(down.getStatusCode()).isEqualTo(503);
        assertThat((Map<String, Object>) down.getResponseObject()).containsEntry("reason", "sql down");
    }

    @Test
    void theIteratorFailsWithoutEndpoints() {
        FlightInfo info = mock(FlightInfo.class);
        when(info.getEndpoints()).thenReturn(List.of());
        when(sql.execute(anyString(), any(CallOption[].class))).thenReturn(info);

        CommonResponseObject response = util.fetchCursorAsync(config(), spec(), null).join();

        assertThat(response.getStatusCode()).isEqualTo(400);
        verify(sql).execute(anyString(), any(CallOption[].class));
    }
}
