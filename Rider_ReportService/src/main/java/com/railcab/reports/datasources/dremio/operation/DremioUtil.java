package com.railcab.reports.datasources.dremio.operation;

import com.railcab.reports.constants.EnumHelper;
import com.railcab.reports.constants.EnumHelper.OperationsEnum;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.datasources.dto.MongoDataResponse;
import com.railcab.reports.datasources.dremio.catalog.DremioAuthClient;
import com.railcab.reports.datasources.dremio.catalog.DremioCatalogClient;
import com.railcab.reports.datasources.dremio.config.DremioFlightConnectionFactory;
import com.railcab.reports.datasources.dremio.config.DremioFlightContext;
import com.railcab.reports.datasources.dremio.cursor.BatchToRowIterator;
import com.railcab.reports.datasources.dremio.cursor.DremioFlightIterator;
import com.railcab.reports.datasources.dremio.cursor.DremioResultCursor;
import com.railcab.reports.datasources.dremio.query.DremioQueryBuilderEngine;
import com.railcab.reports.datasources.model.DatabaseConfig;
import com.railcab.reports.setup.reportsconfig.model.JoinConfig;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.arrow.flight.FlightClient;
import org.apache.arrow.flight.FlightInfo;
import org.apache.arrow.flight.Location;
import org.apache.arrow.flight.grpc.CredentialCallOption;
import org.apache.arrow.flight.sql.FlightSqlClient;
import org.apache.arrow.memory.BufferAllocator;
import org.apache.arrow.memory.RootAllocator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.CompletableFuture;

@Slf4j
@Component
@Lazy
@RequiredArgsConstructor
public class DremioUtil {

    private final DremioQueryBuilderEngine queryBuilder;
    private final DremioFlightConnectionFactory flightFactory;
    private final DremioAuthClient authClient;
    private final DremioCatalogClient catalogClient;
    @Value("${dremio.ui.port}")
    public String dremioUiPort;


    public CompletableFuture<CommonResponseObject> testConnectionAsync(DatabaseConfig config, OperationsEnum operation, String dataset, ReportSpec spec) {
        return CompletableFuture.supplyAsync(() -> {
            String corr = ReportsConstants.DREMIO_CORR_PREFIX + java.util.UUID.randomUUID().toString().substring(0, 8);
            long startMs = System.currentTimeMillis();
            log.info(ReportsConstants.LOG_DREMIO_TEST_START, corr, operation, dataset);
            try (DremioFlightContext ctx = flightFactory.create(config)) {
                log.info(ReportsConstants.LOG_DREMIO_CONTEXT_READY, corr);
                switch (operation) {
                    case COLLECTIONS -> {
                        return fetchFolders(config);
                    }
                    case COUNT_VALIDATION -> {
                        try {
                            long totalCount = countRecords(config, ctx, dataset, spec, null);
//                            Long maxAllowed = resolveMaxAllowed(spec);
                            Long maxAllowed = 50_000L;
                            log.info("Dremio count validation | dataset={} | totalCount={} | maxAllowed={}", dataset, totalCount, maxAllowed);
                            if (maxAllowed != null && maxAllowed > 0 && totalCount > maxAllowed) {
                                Map<String, Object> response = new HashMap<>();
                                response.put(ReportsConstants.KEY_FAILURE_CODE, ReportsConstants.USER_CODE_ROW_COUNT_EXCEEDED);
                                response.put("allowed", maxAllowed);
                                response.put("found", totalCount);
                                return new CommonResponseObject(false, "Row count exceeded the allowed limit", response, 409, Instant.now());
                            }
                            return new CommonResponseObject(true, "Count validation successful", null, 200, Instant.now());
                        } catch (Exception e) {
                            log.error("Dremio COUNT_VALIDATION failed | dataset={}", dataset, e);
                            return new CommonResponseObject(false, ReportsConstants.MSG_DATA_SOURCE_UNAVAILABLE, Map.of(ReportsConstants.KEY_FAILURE_CODE, ReportsConstants.USER_CODE_DATA_SOURCE_DOWN), 503, Instant.now());
                        }
                    }
                    case FIELDS -> {
                        return fetchColumns(config, dataset);
                    }
                    case TEST -> {
                        log.info(ReportsConstants.LOG_DREMIO_TEST_FLOW, corr);
                        return Test(config);
                    }
                    default -> {
                        log.warn(ReportsConstants.LOG_DREMIO_UNSUPPORTED_OP, corr, operation);
                        return new CommonResponseObject(false, ReportsConstants.MSG_DREMIO_OP_NOT_SUPPORTED, null, 400, Instant.now());
                    }
                }
            } catch (Exception e) {
                log.error(ReportsConstants.LOG_DREMIO_FLIGHT_ERROR, corr, e);
                return new CommonResponseObject(false, e.getMessage(), null, 500, Instant.now());
            } finally {
                log.info(ReportsConstants.LOG_DREMIO_TEST_END, corr, (System.currentTimeMillis() - startMs));
            }
        });
    }

    public CompletableFuture<CommonResponseObject> testConnectionData(DatabaseConfig config, OperationsEnum operation, String dataset, ReportSpec spec,String merchantId) {
        return CompletableFuture.supplyAsync(() -> {
            String corr = ReportsConstants.DREMIO_CORR_PREFIX + java.util.UUID.randomUUID().toString().substring(0, 8);
            long startMs = System.currentTimeMillis();
            log.info(ReportsConstants.LOG_DREMIO_TEST_START, corr, operation, dataset);
            try (DremioFlightContext ctx = flightFactory.create(config)) {
                log.info(ReportsConstants.LOG_DREMIO_CONTEXT_READY, corr);
                switch (operation) {
                    case DATA -> {
                        log.info(ReportsConstants.LOG_DREMIO_DATA_FLOW, corr);
                        try (DremioFlightIterator it = (DremioFlightIterator) getRecordsCursor(config, ctx, dataset, spec,merchantId, corr)) {
                            log.info(ReportsConstants.LOG_DREMIO_CURSOR_PROBE, corr);
                            if (it.hasNext()) {
                                List<Map<String, Object>> firstBatch = it.next();
                                if (!firstBatch.isEmpty()) {
                                    Map<String, Object> firstRow = firstBatch.get(0);
                                    log.info(ReportsConstants.LOG_DREMIO_FIRST_BATCH, corr, firstBatch.size(), firstRow.size(), firstRow.keySet().stream().limit(10).toList());
                                } else {
                                    log.warn(ReportsConstants.LOG_DREMIO_FIRST_BATCH_EMPTY, corr);
                                }

                                long took = System.currentTimeMillis() - startMs;
                                return new CommonResponseObject(true, ReportsConstants.MSG_DREMIO_DATA_SUCCESS, null, 200, Instant.now());
                            } else {
                                log.warn(ReportsConstants.LOG_DREMIO_NO_ROWS, corr);
                                long took = System.currentTimeMillis() - startMs;
                                return new CommonResponseObject(true, ReportsConstants.MSG_DREMIO_NO_DATA, null, 204, Instant.now());
                            }
                        }
                    }

                    case COUNT_VALIDATION -> {
                        try {
                            long totalCount = countRecords(config, ctx, dataset, spec, merchantId);
//                            Long maxAllowed = resolveMaxAllowed(spec);
                            Long maxAllowed = 50_000L;
                            log.info("Dremio count validation | dataset={} | totalCount={} | maxAllowed={}", dataset, totalCount, maxAllowed);
                            if (maxAllowed != null && maxAllowed > 0 && totalCount > maxAllowed) {
                                Map<String, Object> response = new HashMap<>();
                                response.put(ReportsConstants.KEY_FAILURE_CODE, ReportsConstants.USER_CODE_ROW_COUNT_EXCEEDED);
                                response.put("allowed", maxAllowed);
                                response.put("found", totalCount);
                                return new CommonResponseObject(false, "Row count exceeded the allowed limit", response, 409, Instant.now());
                            }
                            return new CommonResponseObject(true, "Count validation successful", null, 200, Instant.now());
                        } catch (Exception e) {
                            log.error("Dremio COUNT_VALIDATION failed | dataset={}", dataset, e);
                            return new CommonResponseObject(false, ReportsConstants.MSG_DATA_SOURCE_UNAVAILABLE, Map.of(ReportsConstants.KEY_FAILURE_CODE, ReportsConstants.USER_CODE_DATA_SOURCE_DOWN), 503, Instant.now());
                        }
                    }
                    default -> {
                        log.warn(ReportsConstants.LOG_DREMIO_UNSUPPORTED_OP, corr, operation);
                        return new CommonResponseObject(false, ReportsConstants.MSG_DREMIO_OP_NOT_SUPPORTED, null, 400, Instant.now());
                    }
                }
            } catch (Exception e) {
                log.error(ReportsConstants.LOG_DREMIO_FLIGHT_ERROR, corr, e);
                return new CommonResponseObject(false, e.getMessage(), null, 500, Instant.now());
            } finally {
                log.info(ReportsConstants.LOG_DREMIO_TEST_END, corr, (System.currentTimeMillis() - startMs));
            }
        });
    }

    public CompletableFuture<CommonResponseObject> retrieveRowCount(DatabaseConfig config, String dataset, ReportSpec spec, String merchantId) {
        return CompletableFuture.supplyAsync(() -> {
            String corr = ReportsConstants.DREMIO_CORR_PREFIX + java.util.UUID.randomUUID().toString().substring(0, 8);
            long startMs = System.currentTimeMillis();
            log.info(ReportsConstants.LOG_DREMIO_TEST_START, corr, OperationsEnum.COUNT_RETRIEVAL, dataset);
            try (DremioFlightContext ctx = flightFactory.create(config)) {
                long totalCount = countRecordsForRetrieval(config, ctx, dataset, spec, merchantId);
                Map<String, Object> response = new HashMap<>();
                response.put("found", totalCount);
                log.info("Dremio count retrieval | dataset={} | totalCount={}", dataset, totalCount);
                return new CommonResponseObject(true, "Count retrieval successful", response, 200, Instant.now());
            } catch (Exception e) {
                log.error("Dremio COUNT_RETRIEVAL failed | dataset={}", dataset, e);
                return new CommonResponseObject(false, ReportsConstants.MSG_DATA_SOURCE_UNAVAILABLE, Map.of(ReportsConstants.KEY_FAILURE_CODE, ReportsConstants.USER_CODE_DATA_SOURCE_DOWN), 503, Instant.now());
            } finally {
                log.info(ReportsConstants.LOG_DREMIO_TEST_END, corr, (System.currentTimeMillis() - startMs));
            }
        });
    }

    private String resolveDatasetPath(String catalogName, String source, String table) {
        return "\"" + catalogName + "\".\"" + source + "\".\"" + table + "\"";
    }

//    private Iterator<List<Map<String, Object>>> getRecordsCursor(DatabaseConfig config, DremioFlightContext ctx, String dataset, ReportSpec spec,String merchantId, String corr) throws Exception {
//        String resolvedDataset = resolveDatasetPath(config.getCatalogName(), config.getSource(), dataset);
//        String select = resolveProjection(spec);
//        String userWhere = queryBuilder.buildWhereClause(spec.getFilters());
//        String freqWhere = buildFrequencyWhereClause(spec);
//        String finalWhere = "";
//        if (!freqWhere.isEmpty() && !userWhere.isEmpty()) {
//            finalWhere = ReportsConstants.SQL_WHERE + " (" + freqWhere + ") AND " + userWhere.replaceFirst(ReportsConstants.SQL_WHERE, "");
//        } else if (!freqWhere.isEmpty()) {
//            finalWhere = ReportsConstants.SQL_WHERE + " " + freqWhere;
//        } else {
//            finalWhere = userWhere;   // Its like a Query
//        }
//        String merchantCondition = null;
//        if (spec.isMerchantSpecific() && merchantId != null) {
//            merchantCondition = "merchant_id = '" + merchantId + "'";
//        }
//        // If its Preconfigured no need to send the Query if its Realtime we need to pass the Query!.
//        int limit = ReportsConstants.DREMIO_DEFAULT_LIMIT;
//        String joinClause = "";
//        if (spec.getJoins() != null && !spec.getJoins().isEmpty()) {
//            joinClause = buildJoinClause(spec);
//        }
//        String sql = ReportsConstants.SQL_SELECT + select + ReportsConstants.SQL_FROM + resolvedDataset + " " + joinClause + " " + finalWhere + ReportsConstants.SQL_LIMIT + limit;
//
////        String sql = ReportsConstants.SQL_SELECT + select + ReportsConstants.SQL_FROM + resolvedDataset + " " + finalWhere + ReportsConstants.SQL_LIMIT + limit;
//        log.info(ReportsConstants.LOG_DREMIO_SQL, corr, sql);
//        long t0 = System.currentTimeMillis();
//        FlightInfo info = ctx.sql().execute(sql, ctx.auth());
//        long t1 = System.currentTimeMillis();
//        int epCount = (info.getEndpoints() == null) ? 0 : info.getEndpoints().size();
//        log.info(ReportsConstants.LOG_DREMIO_FLIGHTINFO, corr, (t1 - t0), epCount, info.getRecords());
//        if (epCount == 0) {
//            log.warn(ReportsConstants.LOG_DREMIO_NO_ENDPOINTS, corr);
//        } else {
//            for (int i = 0; i < Math.min(epCount, 5); i++) {
//                log.info(ReportsConstants.LOG_DREMIO_ENDPOINT_TICKET, corr, i, info.getEndpoints().get(i).getTicket() != null);
//            }
//            if (epCount > 5) {
//                log.info(ReportsConstants.LOG_DREMIO_ENDPOINTS_MORE, corr, (epCount - 5));
//            }
//        }
//        // IMPORTANT: return iterator that can handle multiple endpoints.
//        return new DremioFlightIterator(ctx.sql(), info, ctx.auth(), 5000);
//    }

private Iterator<List<Map<String, Object>>> getRecordsCursor(
    DatabaseConfig config,
    DremioFlightContext ctx,
    String dataset,
    ReportSpec spec,
    String merchantId,
    String corr) throws Exception {

    String resolvedDataset = resolveDatasetPath(config.getCatalogName(), config.getSource(), dataset);
    String select = resolveProjection(spec);

    String userWhere = queryBuilder.buildWhereClause(spec.getFilters());
    String freqWhere = hasDateFieldOverride(spec) ? "" : buildFrequencyWhereClause(spec);

    List<String> conditions = new ArrayList<>();

    // Frequency condition
    if (freqWhere != null && !freqWhere.isBlank()) {
        conditions.add("(" + freqWhere + ")");
    }

    // User filter condition (includes product filter if present)
    if (userWhere != null && !userWhere.isBlank()) {
        conditions.add(userWhere.replaceFirst("(?i)" + ReportsConstants.SQL_WHERE, "").trim());
    }

    // Merchant condition
    if (spec.isMerchantSpecific() && merchantId != null) {
        log.info("MERCHANT ID USED: {}", merchantId);
        log.info("IS MERCHANT SPECIFIC: {}", spec.isMerchantSpecific());
        conditions.add(buildMerchantCondition(spec, merchantId));
    }

    // Final WHERE
    String finalWhere = "";
    if (!conditions.isEmpty()) {
        finalWhere = ReportsConstants.SQL_WHERE + " " + String.join(" AND ", conditions);
    }

    int limit = ReportsConstants.DREMIO_DEFAULT_LIMIT;

    String joinClause = "";
    if (spec.getJoins() != null && !spec.getJoins().isEmpty()) {
        joinClause = buildJoinClause(spec);
    }

    String sql = ReportsConstants.SQL_SELECT + select +
        ReportsConstants.SQL_FROM + resolvedDataset + " " +
        joinClause + " " +
        finalWhere + " " +
        ReportsConstants.SQL_LIMIT + limit;

    log.info(ReportsConstants.LOG_DREMIO_SQL, corr, sql);

    FlightInfo info = ctx.sql().execute(sql, ctx.auth());

    return new DremioFlightIterator(ctx.sql(), info, ctx.auth(), 5000);
}

    /*
     * ================= COUNT (Validation) =================
     */
    public long countRecords(DatabaseConfig config, DremioFlightContext ctx, String dataset, ReportSpec spec) throws Exception {
        return countRecords(config, ctx, dataset, spec, null);
    }

    public long countRecords(DatabaseConfig config, DremioFlightContext ctx, String dataset, ReportSpec spec,
                             String merchantId) throws Exception {
        //  SAME HARD-CODED PARQUET PATH
//        String resolvedDataset = "\"" + ReportsConstants.DREMIO_SCHEMA_SWITCH + "\".\"" + dataset + "\".\"" + ReportsConstants.DREMIO_DATASET_LATEST + "\".\"" + ReportsConstants.DREMIO_PART_0000 + "\"";
        String resolvedDataset = resolveDatasetPath(config.getCatalogName(), config.getSource(), dataset);
        String where = buildCombinedWhereClause(spec, merchantId);
        String sql = "SELECT COUNT(1) AS cnt FROM " + resolvedDataset + " " + where;
        log.info(ReportsConstants.LOG_DREMIO_COUNT_SQL, sql);
        FlightInfo info = ctx.sql().execute(sql, ctx.auth());
        try (DremioFlightIterator it = new DremioFlightIterator(ctx.sql(), info, ctx.auth(), 5000)) {
            if (it.hasNext()) {
                List<Map<String, Object>> firstBatch = it.next();
                if (!firstBatch.isEmpty()) {
                    return ((Number) firstBatch.get(0).get("cnt")).longValue();
                }
            }
        }
        return 0L;
    }

    private long countRecordsForRetrieval(DatabaseConfig config, DremioFlightContext ctx, String dataset, ReportSpec spec) throws Exception {
        return countRecordsForRetrieval(config, ctx, dataset, spec, null);
    }

    private long countRecordsForRetrieval(DatabaseConfig config, DremioFlightContext ctx, String dataset, ReportSpec spec,
                                          String merchantId) throws Exception {
        String resolvedDataset = resolveDatasetPath(config.getCatalogName(), config.getSource(), dataset);
        String where = buildCombinedWhereClause(spec, merchantId);
        String sql = "SELECT COUNT(1) AS cnt FROM " + resolvedDataset + " " + where;
        log.info(ReportsConstants.LOG_DREMIO_COUNT_SQL, sql);
        FlightInfo info = ctx.sql().execute(sql, ctx.auth());
        try (DremioFlightIterator it = new DremioFlightIterator(ctx.sql(), info, ctx.auth(), 5000)) {
            if (it.hasNext()) {
                List<Map<String, Object>> firstBatch = it.next();
                if (!firstBatch.isEmpty()) {
                    return ((Number) firstBatch.get(0).get("cnt")).longValue();
                }
            }
        }
        return 0L;
    }

private String buildCombinedWhereClause(ReportSpec spec, String merchantId) {
    if (spec == null) {
        return "";
    }
    List<String> conditions = new ArrayList<>();
    String userWhere = queryBuilder.buildWhereClause(spec.getFilters());
    String freqWhere = hasDateFieldOverride(spec) ? "" : buildFrequencyWhereClause(spec);
    if (freqWhere != null && !freqWhere.isBlank()) {
        conditions.add("(" + freqWhere + ")");
    }
    if (userWhere != null && !userWhere.isBlank()) {
        conditions.add(userWhere.replaceFirst("(?i)" + ReportsConstants.SQL_WHERE, "").trim());
    }
    String merchantCondition = buildMerchantCondition(spec, merchantId);
    if (merchantCondition != null) {
        conditions.add(merchantCondition);
    }
    return conditions.isEmpty() ? "" : ReportsConstants.SQL_WHERE + " " + String.join(" AND ", conditions);
}

private boolean hasDateFieldOverride(ReportSpec spec) {
    if (spec == null || spec.getFilters() == null || spec.getFilters().isEmpty()) {
        return false;
    }
    String dateField = spec.getDateFieldName();
    if (dateField == null || dateField.isBlank()) {
        return false;
    }
    return spec.getFilters().stream()
            .filter(Objects::nonNull)
            .map(filter -> filter.getFieldName())
            .filter(Objects::nonNull)
            .anyMatch(fieldName -> normalizeFieldName(fieldName).equals(normalizeFieldName(dateField)));
}

private String normalizeFieldName(String fieldName) {
    return fieldName.replace("\"", "").trim();
}

private String buildMerchantCondition(ReportSpec spec, String merchantId) {
    if (spec == null || !spec.isMerchantSpecific()) {
        return null;
    }
    if (merchantId == null || merchantId.isBlank()) {
        throw new IllegalArgumentException("Merchant-specific Dremio report requires merchantId");
    }
    return "\"MID\" = '" + escapeSqlLiteral(merchantId.trim()) + "'";
}

private String escapeSqlLiteral(String value) {
    return value.replace("'", "''");
}


    private String resolveProjection(ReportSpec spec) {
        Map<String, String> columns = spec.getCustomizedHeaderColumns();
        if (columns == null || columns.isEmpty()) {
            return "*";
        }
        List<String> projections = new ArrayList<>();

        for (Map.Entry<String, String> entry : columns.entrySet()) {
            // ── FIX: sanitize dot-notation key → underscore before building SQL ──
            String column = entry.getKey().replace(".", "_");
            String aliasName = entry.getValue();
            log.info("..............................................................{}", column);
            String resolvedColumn;

            if (column.contains(".") && spec.getJoins() != null && !spec.getJoins().isEmpty()) {
                String[] parts = column.split("\\.", 2);
                String collection = parts[0];
                String field = parts[1];
                boolean joinMatched = false;
                for (JoinConfig join : spec.getJoins()) {
                    if (collection.equals(join.getFromCollection())) {
                        String alias = join.getAlias();
                        if (alias == null || alias.isBlank()) {
                            alias = join.getFromCollection();
                        }
                        resolvedColumn = alias + ".\"" + field + "\"";
                        projections.add(resolvedColumn + " AS \"" + column + "\"");
                        joinMatched = true;
                        break;
                    }
                }
                if (!joinMatched) {
                    projections.add("\"" + column + "\" AS \"" + column + "\"");
                }
            } else {
                projections.add("\"" + column + "\" AS \"" + column + "\"");
            }
        }
        return String.join(",", projections);
    }

private Map<String, String> resolveProjectionColumns(ReportSpec spec) {
    Map<String, String> columns = new LinkedHashMap<>();
    if (spec.getCustomizedHeaderColumns() != null && !spec.getCustomizedHeaderColumns().isEmpty()) {
        spec.getCustomizedHeaderColumns().forEach((field, alias) -> {
            if (field != null && !field.isBlank()) {
                columns.put(field, alias == null || alias.isBlank() ? field : alias);
            }
        });
    } else if (spec.getHeaderColumns() != null && !spec.getHeaderColumns().isEmpty()) {
        for (String field : spec.getHeaderColumns()) {
            if (field != null && !field.isBlank()) {
                columns.put(field, field);
            }
        }
    }
    if (columns.isEmpty()) {
        throw new IllegalArgumentException(ReportsConstants.ERR_REPORT_COLUMNS_REQUIRED);
    }
    return columns;
}

private String buildOrderByClause(ReportSpec spec) {
    String dateField = null;
    if (spec.getBaseDateFieldName() != null && !spec.getBaseDateFieldName().isBlank()) {
        dateField = spec.getBaseDateFieldName();
    } else if (spec.getDateFieldName() != null && !spec.getDateFieldName().isBlank()) {
        dateField = spec.getDateFieldName();
    } else if (spec.getMultiCollectionDateFieldName() != null && !spec.getMultiCollectionDateFieldName().isEmpty()) {
        dateField = spec.getMultiCollectionDateFieldName().values().stream()
                .filter(v -> v != null && !v.isBlank())
                .findFirst()
                .orElse(null);
    }
    if (dateField == null || dateField.isBlank()) {
        return "";
    }
    return " ORDER BY " + quoteOrderByField(dateField) + " ASC";
}

private String quoteOrderByField(String field) {
    if (field.contains(".")) {
        String[] parts = field.split("\\.");
        if (parts.length == 2) {
            return parts[0] + ".\"" + parts[1] + "\"";
        }
    }
    return "\"" + field + "\"";
}

    public CompletableFuture<CommonResponseObject> fetchCursorAsync(DatabaseConfig config, ReportSpec spec,String merchantId) {
        String dataset;
        if (spec.isView()) {
            dataset = spec.getViewName();
            config.getSource();
        } else {
            dataset = spec.getSourceCollection();
        }
        return CompletableFuture.supplyAsync(() -> {
            String corr = "DREMIO-" + java.util.UUID.randomUUID().toString().substring(0, 8);
            long startMs = System.currentTimeMillis();
            log.info(ReportsConstants.LOG_DREMIO_FETCH_CURSOR_START, corr, dataset);
            try {
                DremioFlightContext ctx = flightFactory.create(config); // â— NOT try-with-resources here
                log.info(ReportsConstants.LOG_DREMIO_CONTEXT_CREATED, corr);
                Iterator<List<Map<String, Object>>> batchIterator = getRecordsCursor(config, ctx, dataset, spec,merchantId, corr);
                // Wrap iterator + ctx so ctx closes only after consumer finishes
//				DremioResultCursor cursor = new DremioResultCursor(ctx, iterator);
                Iterator<Map<String, Object>> rowIterator = new BatchToRowIterator(batchIterator);
                DremioResultCursor cursor = new DremioResultCursor(ctx, rowIterator);
                log.info(ReportsConstants.LOG_DREMIO_CURSOR_READY, corr);
                return new CommonResponseObject(true, "Cursor fetched", cursor, 200, Instant.now());
            } catch (IllegalArgumentException e) {
                log.warn("Dremio cursor request rejected | dataset={} | reason={}", dataset, e.getMessage());
                return new CommonResponseObject(false,
                        e.getMessage(),
                        Map.of(ReportsConstants.KEY_FAILURE_CODE, ReportsConstants.USER_CODE_GENERATION_ERROR),
                        400,
                        Instant.now());
            } catch (Exception e) {
                log.error(ReportsConstants.LOG_DREMIO_FETCH_CURSOR_FAILED, corr, e);
                return new CommonResponseObject(false,
                        ReportsConstants.USER_MSG_DATA_SOURCE_DOWN,
                        Map.of(ReportsConstants.KEY_FAILURE_CODE, ReportsConstants.USER_CODE_DATA_SOURCE_DOWN,
                                "reason", e.getMessage()),
                        503,
                        Instant.now());
            } finally {
                log.info(ReportsConstants.LOG_DREMIO_FETCH_CURSOR_END, corr, (System.currentTimeMillis() - startMs));
            }
        });
    }

    public CommonResponseObject Test(DatabaseConfig config) {
        String corr = "DREMIO-" + UUID.randomUUID().toString().substring(0, 8);
        log.info(ReportsConstants.LOG_DREMIO_CONN_TEST_START, corr);
        BufferAllocator allocator = new RootAllocator(Long.MAX_VALUE);
        FlightClient client = null;
        try {
            URI uri = URI.create(config.getDremioDatabaseUri().replace("jdbc:", ""));
            String host = uri.getHost();
            int port = uri.getPort();
            boolean tls = (port == 443 || port == 32011);
            log.info(ReportsConstants.LOG_DREMIO_CONN_CREATE_CLIENT, corr, host, port, tls);
            Location location = tls ? Location.forGrpcTls(host, port) : Location.forGrpcInsecure(host, port);
            client = FlightClient.builder(allocator, location).build();
            CredentialCallOption auth = client.authenticateBasicToken(config.getUsername(), config.getPassword()).orElseThrow(() -> new IllegalStateException("Authentication failed"));
            FlightSqlClient sqlClient = new FlightSqlClient(client);
            //  Minimal safe query
            sqlClient.execute("SELECT 1", auth);
            MongoDataResponse testData = new MongoDataResponse();
            testData.setConnectionActive(true);
            log.info(ReportsConstants.LOG_DREMIO_CONN_SUCCESS, corr);
            return new CommonResponseObject(true, "Dremio connection successful", testData, 200, Instant.now());
        } catch (Exception e) {
            log.error(ReportsConstants.LOG_DREMIO_CONN_FAILED, corr, e);
            return new CommonResponseObject(false, "Dremio connection failed: " + e.getMessage(), null, 500, Instant.now());
        } finally {
            try {
                if (client != null) client.close();
            } catch (Exception ignored) {
            }
            try {
                allocator.close();
            } catch (Exception ignored) {
            }
        }
    }

    public CommonResponseObject fetchFolders(DatabaseConfig config) {
        try {
            //  Extract Dremio UI base URL
            String baseUrl = extractBaseUrl(config.getDremioDatabaseUri());
            // Login and get token
            String token = authClient.login(baseUrl, config.getUsername(), config.getPassword());
            // Fetch folders
            List<String> folders = catalogClient.getFolders(baseUrl, token, config.getCatalogName(), config.getSource());
            // Success response
            MongoDataResponse data = new MongoDataResponse();
            data.setCollections(folders);
            return new CommonResponseObject(true, "Folders fetched successfully from Dremio", data, 200, Instant.now());
        } catch (Exception ex) {
            log.error(ReportsConstants.LOG_DREMIO_FETCH_FOLDERS_FAILED, ex);
            //  Failure response (never return null)
            return new CommonResponseObject(false, "Failed to fetch folders from Dremio: " + ex.getMessage(), null, 500, Instant.now());
        }
    }

    public CommonResponseObject fetchColumns(DatabaseConfig config, String collectionName) {
        try {
            // 1ï¸ Extract Dremio UI base URL
          String baseUrl = extractBaseUrl(config.getDremioDatabaseUri());
          //  String baseUrl = dremioUiPort;
            // 2ï¸ Login and get token
            String token = authClient.login(baseUrl, config.getUsername(), config.getPassword());
            // 3ï¸ Fetch folders
            List<String> columns = catalogClient.fetchDatasetColumnsWithoutQuery(baseUrl, token, config.getCatalogName(), config.getSource(), collectionName);
            // 4ï¸ Success response
            MongoDataResponse data = new MongoDataResponse();
            data.setFields(columns);
            return new CommonResponseObject(true, "Folders fetched successfully from Dremio", data, 200, Instant.now());
        } catch (Exception ex) {
            log.error(ReportsConstants.LOG_DREMIO_FETCH_FOLDERS_FAILED, ex);
            // 5ï¸ Failure response (never return null)
            return new CommonResponseObject(false, "Failed to fetch folders from Dremio: " + ex.getMessage(), null, 500, Instant.now());
        }
    }

    private String extractBaseUrl(String jdbcUrl) {
        String cleaned = jdbcUrl.replace("jdbc:arrow-flight-sql://", "");
        String host = cleaned.split(":")[0];
        return "http://" + host + ":" + dremioUiPort;
    }

    private String buildJoinClause(ReportSpec spec) {
        if (spec.getJoins() == null || spec.getJoins().isEmpty()) {
            return "";
        }
        StringBuilder joins = new StringBuilder();
        for (JoinConfig join : spec.getJoins()) {
            String alias = join.getAlias();
            if (alias == null || alias.isBlank()) {
                alias = join.getFromCollection();
            }
            String joinType = join.getJoinType() == EnumHelper.JoinType.LEFT ? " LEFT JOIN " : " INNER JOIN ";
            joins.append(joinType).append(join.getFromCollection()).append(" ").append(alias).append(" ON ").append(spec.getBaseCollection()).append(".").append(join.getLocalField()).append(" = ").append(alias).append(".").append(join.getForeignField());
            // Optional join date filter
            if (join.getJoinDateField() != null) {
                String joinDateWhere = buildFrequencyWhereClauseForJoin(spec, alias, join.getJoinDateField());
                if (!joinDateWhere.isEmpty()) {
                    joins.append(" AND ").append(joinDateWhere);
                }
            }
        }
        return joins.toString();
    }

    private String buildFrequencyWhereClauseForJoin(ReportSpec spec, String alias, String field) {
        String freqWhere = hasDateFieldOverride(spec) ? "" : buildFrequencyWhereClause(spec);
        if (freqWhere == null || freqWhere.isBlank()) {
            return "";
        }
        // Replace base field with join field
        return freqWhere.replace(spec.getBaseCollection() + ".", alias + ".").replace("\"" + spec.getDateFieldName() + "\"", "\"" + field + "\"");
    }

    public long countRecords(DatabaseConfig config,DremioFlightContext ctx, DatabaseConfig dataConfig, String dataset, ReportSpec spec) throws Exception {
        String resolvedDataset = resolveDatasetPath(dataConfig.getCatalogName(), dataConfig.getSource(), dataset);
        String where = queryBuilder.buildWhereClause(spec.getFilters());
        String freqWhere = hasDateFieldOverride(spec) ? "" : buildFrequencyWhereClause(spec);
        String finalWhere = "";
        if (!freqWhere.isEmpty() && !where.isEmpty()) {
            finalWhere = " WHERE (" + freqWhere + ") AND " + where.replaceFirst("WHERE", "");
        } else if (!freqWhere.isEmpty()) {
            finalWhere = " WHERE " + freqWhere;
        } else {
            finalWhere = where;
        }
        String sql = "SELECT COUNT(1) AS cnt FROM " + resolvedDataset + " " + finalWhere;
        log.info("Dremio COUNT SQL: {}", sql);
        FlightInfo info = ctx.sql().execute(sql, ctx.auth());
        try (DremioFlightIterator it = new DremioFlightIterator(ctx.sql(), info, ctx.auth(), 5000)) {
            if (it.hasNext()) {
                List<Map<String, Object>> batch = it.next();
                if (!batch.isEmpty()) {
                    return ((Number) batch.get(0).get("cnt")).longValue();
                }
            }
        }
        return 0L;
    }
//    private String buildFrequencyWhereClause(ReportSpec spec) {
//        if (spec.getReportFrequency() == null || spec.getDateFieldName() == null) {
//            return "";
//        }
//        String dateField = "\"" + spec.getDateFieldName() + "\"";
//        return switch (spec.getReportFrequency()) {
//            case DAILY ->
//                    "CAST(" + dateField + " AS DATE) = DATE_ADD(CURRENT_DATE, -1)";
//            case WEEKLY ->
//                    "CAST(" + dateField + " AS DATE) >= DATE_TRUNC('WEEK', DATE_ADD(CURRENT_DATE, -7)) AND " +
//                            "CAST(" + dateField + " AS DATE) < DATE_TRUNC('WEEK', CURRENT_DATE)";
//            case MONTHLY ->
//                    "CAST(" + dateField + " AS DATE) >= DATE_TRUNC('MONTH', DATE_ADD(CURRENT_DATE, -1)) AND " +
//                            "CAST(" + dateField + " AS DATE) < DATE_TRUNC('MONTH', CURRENT_DATE)";
//            default -> "";
//        };
//    }


    private String buildFrequencyWhereClause(ReportSpec spec) {
        if (spec.getReportFrequency() == null || spec.getDateFieldName() == null) {
            return "";
        }
        String dateField = "\"" + spec.getDateFieldName() + "\"";
        return switch (spec.getReportFrequency()) {
            case DAILY ->
                    dateField + " >= CURRENT_DATE - INTERVAL '1' DAY AND " +
                            dateField + " < CURRENT_DATE";
            case WEEKLY ->
                    dateField + " >= DATE_TRUNC('WEEK', CURRENT_DATE - INTERVAL '7' DAY) AND " +
                            dateField + " < DATE_TRUNC('WEEK', CURRENT_DATE)";
            case MONTHLY ->
                    dateField + " >= DATE_TRUNC('MONTH', CURRENT_DATE - INTERVAL '1' MONTH) AND " +
                            dateField + " < DATE_TRUNC('MONTH', CURRENT_DATE)";
            default -> "";
        };
    }
}
