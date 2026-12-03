package com.railcab.reports.datasources.mongo.operation;

import com.mongodb.ConnectionString;
import com.mongodb.MongoClientSettings;
import com.mongodb.client.*;
import com.mongodb.client.model.*;
import com.railcab.reports.configuration.database.ConnectionPoolManager;
import com.railcab.reports.constants.EnumHelper;
import com.railcab.reports.constants.EnumHelper.OperationsEnum;
import com.railcab.reports.constants.EnumHelper.TlsMode;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.datasources.dto.MongoDataResponse;
import com.railcab.reports.datasources.exception.ReportValidationException;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.datasources.model.DatabaseConfig;
import com.railcab.reports.setup.reportsconfig.model.JoinConfig;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.reportsconfig.model.SearchFilterRequest;
import com.railcab.reports.datasources.mongo.config.Timeouts;
import com.railcab.reports.datasources.mongo.config.TlsContextFactory;
import com.railcab.reports.datasources.mongo.cursor.RetryableMongoCursor;
import com.railcab.reports.datasources.mongo.query.MongoDateFilterBuilder;
import com.railcab.reports.datasources.mongo.query.MongoQueryBuilderEngine;
import com.railcab.reports.generation.storage.file.FileStorageService;
import com.railcab.reports.generation.storage.s3.S3Service;
import com.railcab.reports.util.security.HashUtil;
import com.railcab.reports.util.report.ReportRowLimitResolver;
import lombok.extern.slf4j.Slf4j;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import javax.net.ssl.SSLContext;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

@Component
@Lazy
@Slf4j
public class MongoUtil {

    private final MongoDateFilterBuilder dateFilterBuilder;

    private final MongoQueryBuilderEngine queryBuilderEngine;

    private final ConnectionPoolManager poolManager;

    private final FileStorageService fileStorageService;

    private final S3Service s3Service;

    public MongoUtil(MongoDateFilterBuilder dateFilterBuilder, MongoQueryBuilderEngine queryBuilderEngine,
                     ConnectionPoolManager poolManager, FileStorageService fileStorageService, S3Service s3Service) {
        this.dateFilterBuilder = dateFilterBuilder;
        this.queryBuilderEngine = queryBuilderEngine;
        this.poolManager = poolManager;
        this.fileStorageService = fileStorageService;
        this.s3Service = s3Service;
    }

    @Value("${file.s3.region}")
    private String region;

    @Value("${file.s3.bucket}")
    private String bucketName;

    @Value("${file.s3.access-key}")
    private String accessKey;

    @Value("${file.s3.secret-key}")
    private String secretKey;

    @Value("${file.s3.bucketPath}")
    private String bucketPath;

    /**
     * Executes a MongoDB operation with a smart MongoClient configuration.
     *
     * @param uri              MongoDB connection URI
     * @param sslContext       Optional SSL context for secure connections
     * @param invalidHostnames Allow invalid hostnames for SSL
     * @param timeouts         Connection/socket/server selection timeouts
     * @param tlsMode          TLS mode (REQUIRE, DISABLE, etc.)
     * @param action           Function that receives the MongoClient and performs
     *                         the operation
     * @return Result of the action function
     * @throws Exception if MongoClient creation or operation fails
     */
    public <T> CompletableFuture<T> withClientSmartAsync(String uri, SSLContext sslContext, boolean invalidHostnames, Timeouts timeouts, TlsMode tlsMode, Function<MongoClient, T> action) {

        return CompletableFuture.supplyAsync(() -> {
            log.info(ReportsConstants.LOG_MONGO_INIT_CLIENT, HashUtil.sha256(uri));
            MongoClientSettings.Builder builder = MongoClientSettings.builder().applyConnectionString(new ConnectionString(uri)).retryReads(true).retryWrites(true).applyToSocketSettings(socket -> socket.connectTimeout(timeouts.connectMs, TimeUnit.MILLISECONDS).readTimeout(0, TimeUnit.MILLISECONDS) // Given unlimited readtimeout for Reading data from
                    // Mongo DB.
            ).applyToClusterSettings(cluster -> cluster.serverSelectionTimeout(timeouts.serverSelectMs, TimeUnit.MILLISECONDS));

            if (sslContext != null) {
                builder.applyToSslSettings(ssl -> {
                    ssl.enabled(true);
                    ssl.context(sslContext);
                    ssl.invalidHostNameAllowed(true);
                });
            } else {
                builder.applyToSslSettings(ssl -> {
                    ssl.enabled(true);
                    ssl.invalidHostNameAllowed(true);
                });
            }
            String sslFingerprint = (sslContext != null) ? Integer.toHexString(System.identityHashCode(sslContext)) : ReportsConstants.SSL_FINGERPRINT_NONE;
            String key = ReportsConstants.MONGO_POOL_KEY_PREFIX + HashUtil.sha256(uri + ReportsConstants.REPORT_TRACKER_KEY_SEPARATOR + sslFingerprint + ReportsConstants.REPORT_TRACKER_KEY_SEPARATOR + invalidHostnames + ReportsConstants.REPORT_TRACKER_KEY_SEPARATOR + tlsMode);
            MongoClient client = poolManager.getOrCreate(key, () -> MongoClients.create(builder.build()));
            log.info(ReportsConstants.LOG_MONGO_CLIENT_CREATED);
            return action.apply(client);
        });
    }

    public CompletableFuture<CommonResponseObject> testConnectionAsync(DatabaseConfig databaseConfig, OperationsEnum operation,
                                                                       String CollectionName, ReportSpec spec,
                                                                       SystemConfiguration systemConfig) {
        return testConnectionAsync(databaseConfig, operation, CollectionName, spec, systemConfig, null);
    }

    public CompletableFuture<CommonResponseObject> testConnectionAsync(DatabaseConfig databaseConfig, OperationsEnum operation,
                                                                       String CollectionName, ReportSpec spec,
                                                                       SystemConfiguration systemConfig, String merchantId) {
        return CompletableFuture.supplyAsync(() -> {
            try {
//                MultipartFile pemPrivateKeyRes = s3Service.loadMultipartFileFromS3(bucketName, s3Service.extractObjectKeyFromS3Url(databaseConfig.getPemPrivateKey().getFilePath()), region, accessKey, secretKey);
//                MultipartFile pemCertificateRes = s3Service.loadMultipartFileFromS3(bucketName, s3Service.extractObjectKeyFromS3Url(databaseConfig.getPemCertificate().getFilePath()), region, accessKey, secretKey);
                MultipartFile pemPrivateKeyRes = fileStorageService.loadFileAsMultipartFile(databaseConfig.getPemPrivateKey().getFileName());
                MultipartFile pemCertificateRes = fileStorageService.loadFileAsMultipartFile(databaseConfig.getPemCertificate().getFileName());
                log.info(ReportsConstants.LOG_MONGO_DB_CONFIG, databaseConfig);
                boolean tlsEnabled = databaseConfig.getDatabaseUri().contains(ReportsConstants.URI_PARAM_TLS_TRUE) || databaseConfig.getDatabaseUri().contains(ReportsConstants.URI_PARAM_SSL_TRUE);
                boolean hasCerts = (pemPrivateKeyRes != null && pemPrivateKeyRes.getSize() > 0) || (pemCertificateRes != null && pemCertificateRes.getSize() > 0);
                SSLContext sslContext = null;
                if (tlsEnabled && hasCerts) {
                    byte[] p12 = pemPrivateKeyRes != null ? pemPrivateKeyRes.getBytes() : null;
                    char[] p12Pass = databaseConfig.getKeyStorePassword() != null ? databaseConfig.getKeyStorePassword().toCharArray() : new char[0];
                    byte[] ca = pemCertificateRes != null ? pemCertificateRes.getBytes() : null;
                    sslContext = buildSslContext(p12, p12Pass, ca);
                }
                var timeouts = new Timeouts(5000, 5000, 30000);
                boolean invalidHostnames = databaseConfig.getDatabaseUri().contains(ReportsConstants.URI_PARAM_TLS_ALLOW_INVALID_HOSTNAMES) || databaseConfig.getDatabaseUri().contains(ReportsConstants.URI_PARAM_SSL_INVALID_HOSTNAME_ALLOWED);
                TlsMode mode = TlsMode.REQUIRE;
                String dbName = new ConnectionString(databaseConfig.getDatabaseUri()).getDatabase();
                Object collections = null;
                List<String> fields = null;
                List<Map<String, Object>> docs = null;
                switch (operation) {
                    case COLLECTIONS:
                        collections = withClientSmartAsync(databaseConfig.getDatabaseUri(), sslContext, invalidHostnames, timeouts, mode, client -> queryBuilderEngine.listCollections(client, databaseConfig.getDatabaseUri())).join();
                        break;
                    case FIELDS:
                        fields = withClientSmartAsync(databaseConfig.getDatabaseUri(), sslContext, invalidHostnames, timeouts, mode, client -> queryBuilderEngine.getFields(client, dbName, CollectionName, 10)).join();
                        break;
                    case COUNT_VALIDATION:
                        try {
                            withClientSmartAsync(databaseConfig.getDatabaseUri(), sslContext, invalidHostnames, timeouts, mode, client -> {
                                boolean valid = validateReportBeforeCursor(client, dbName, CollectionName, spec, systemConfig, merchantId);
                                if (!valid) {
                                    // Explicit failure
                                    throw new ReportValidationException(ReportsConstants.USER_CODE_ROW_COUNT_EXCEEDED, "Row count exceeded the allowed limit", resolveMaxAllowed(spec, systemConfig), null);
                                }
                                return null; // validation-only path
                            }).join();
                            // SUCCESS reaches here ONLY if validation passed
                            return new CommonResponseObject(true, "Count validation successful", null, 200, Instant.now());
                        } catch (CompletionException ce) {
                            Throwable cause = ce.getCause();
                            // VALIDATION FAILURE
                            if (cause instanceof ReportValidationException rve) {
                                Map<String, Object> response = new HashMap<>();
                                response.put(ReportsConstants.KEY_FAILURE_CODE, rve.getErrorCode());
                                if (rve.getAllowed() != null) {
                                    response.put("allowed", rve.getAllowed());
                                }
                                if (rve.getFound() != null) {
                                    response.put("found", rve.getFound());
                                }
                                return new CommonResponseObject(false, rve.getMessage(), response, 409, Instant.now());
                            }
                            // INFRA / UNKNOWN FAILURE
                            return new CommonResponseObject(false, ReportsConstants.MSG_DATA_SOURCE_UNAVAILABLE, Map.of(ReportsConstants.KEY_FAILURE_CODE, ReportsConstants.USER_CODE_DATA_SOURCE_DOWN), 503, Instant.now());
                        }
                    case COUNT_RETRIEVAL:
                        try {
                            Map<String, Object> response = withClientSmartAsync(databaseConfig.getDatabaseUri(), sslContext, invalidHostnames, timeouts, mode, client -> {
                                long totalCount = retrieveReportRowCount(client, dbName, CollectionName, spec, merchantId);
                                Map<String, Object> countData = new HashMap<>();
                                countData.put("found", totalCount);
                                countData.put("allowed", resolveMaxAllowed(spec, systemConfig));
                                return countData;
                            }).join();
                            return new CommonResponseObject(true, "Count retrieval successful", response, 200, Instant.now());
                        } catch (CompletionException ce) {
                            return new CommonResponseObject(false, ReportsConstants.MSG_DATA_SOURCE_UNAVAILABLE, Map.of(ReportsConstants.KEY_FAILURE_CODE, ReportsConstants.USER_CODE_DATA_SOURCE_DOWN), 503, Instant.now());
                        }
                    case DATA:
                        try {
                            MongoCursor<Document> cursor = withClientSmartAsync(databaseConfig.getDatabaseUri(), sslContext, invalidHostnames, timeouts, mode, client -> {
                                // STEP 2: Create cursor only if valid
                                return getRecordsCursor(client, dbName, CollectionName, spec, merchantId);
                            }).join();
                            return new CommonResponseObject(true, ReportsConstants.MSG_MONGO_CURSOR_FETCHED, cursor, 200, Instant.now());
                        } catch (CompletionException ce) {
                            Throwable cause = rootCause(ce);
                            if (cause instanceof IllegalArgumentException) {
                                return new CommonResponseObject(false, cause.getMessage(),
                                        Map.of(ReportsConstants.KEY_FAILURE_CODE, ReportsConstants.USER_CODE_GENERATION_ERROR),
                                        400, Instant.now());
                            }
                            throw ce;
                        }
                    case TEST:
                        Boolean connectionActive = withClientSmartAsync(databaseConfig.getDatabaseUri(), sslContext, invalidHostnames, timeouts, mode, client -> {
                            client.getDatabase(dbName).runCommand(new org.bson.Document(ReportsConstants.MONGO_COMMAND_PING, 1));
                            return true;
                        }).exceptionally(e -> false).join(); // handle exceptions
                        MongoDataResponse testData = new MongoDataResponse();
                        testData.setDatabase(dbName);
                        testData.setConnectionActive(connectionActive);
                        return new CommonResponseObject(connectionActive, connectionActive ? ReportsConstants.MSG_MONGO_CONNECTION_OK : ReportsConstants.MSG_MONGO_CONNECTION_FAILED, testData, connectionActive ? 200 : 500, Instant.now());
                    // Add other cases if needed, wrapped similarly in async
                    default:
                        return new CommonResponseObject(false, ReportsConstants.MSG_MONGO_OPERATION_NOT_SUPPORTED, null, 400, Instant.now());
                }
                // Build response
                MongoDataResponse data = new MongoDataResponse();
                data.setCollectionName(CollectionName);
                data.setCollections(collections);
                data.setFields(fields);
                data.setDatabase(dbName);
                data.setDocs(docs);
                return new CommonResponseObject(true, ReportsConstants.MSG_MONGO_CONNECTION_OK, data, 200, Instant.now());
            } catch (Exception e) {
                log.error(ReportsConstants.LOG_MONGO_CONNECT_FAILED, databaseConfig, e.getMessage(), e);
                Map<String, Object> data = new HashMap<>();
                data.put(ReportsConstants.KEY_DATABASE, null);
                data.put(ReportsConstants.COLLECTIONNAME, ReportsConstants.EMPTY_STRING);
                data.put(ReportsConstants.KEY_ERROR, e.getMessage());
                return new CommonResponseObject(false, ReportsConstants.MSG_MONGO_REQUEST_FAILED, data, 500, Instant.now());
            }
        });
    }

    public SSLContext buildSslContext(byte[] clientPkcs12, char[] clientPassword, byte[] caPem) throws Exception {
        if ((clientPkcs12 == null || clientPkcs12.length == 0) && (caPem == null || caPem.length == 0)) {
            return null;
        }
        return TlsContextFactory.build(clientPkcs12, clientPassword, caPem);
    }

    private Throwable rootCause(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }

    public MongoCursor<Document> getRecordsCursor(MongoClient client, String dbName, String collectionName, ReportSpec spec) {
        return getRecordsCursor(client, dbName, collectionName, spec, null);
    }

    public MongoCursor<Document> getRecordsCursor(MongoClient client, String dbName, String collectionName,
                                                  ReportSpec spec, String merchantId) {
//        if (spec.getSourceCollection() == null || collectionName.isBlank() || spec.getBaseCollection() == null || collectionName.isBlank()) {
//            log.error("Collection name is missing | reportCode={}", spec.getReportCode());
//            throw new IllegalArgumentException(ReportsConstants.ERR_MONGO_COLLECTION_REQUIRED);
//        }
        normalizeDateFilters(spec);
        boolean singleCollection = spec.getSourceCollection() != null && !spec.getSourceCollection().isBlank();
        boolean relationalCollection = spec.getBaseCollection() != null && !spec.getBaseCollection().isBlank();
        if (!singleCollection && !relationalCollection) {
            throw new IllegalArgumentException(ReportsConstants.ERR_MONGO_COLLECTION_REQUIRED);
        }
        if (Boolean.TRUE.equals(spec.getRelationalJoin())) {
            return getRelationalCursor(client, dbName, spec, merchantId);
        }
        MongoCollection<Document> collection = client.getDatabase(dbName).getCollection(collectionName);
        List<Bson> conditions = new ArrayList<>();
        if (Boolean.TRUE.equals(spec.getFetchEntireCollection())) {
            log.info("Fetching entire collection: {}", collectionName);
            // DO NOTHING â†’ no filters added
        } else {
            String dateField = resolveDateField(spec, collectionName);
            boolean hasCustomFilters = Boolean.TRUE.equals(spec.isFiltersRequired())
                    && spec.getFilters() != null && !spec.getFilters().isEmpty();
            boolean filtersTargetDateField = hasCustomFilters
                    && spec.getFilters().stream().anyMatch(f -> dateField.equals(f.getFieldName()));
            if (hasCustomFilters) {
                Bson extra = queryBuilderEngine.buildQuery(spec.getFilters());
                if (extra != null) {
                    conditions.add(extra);
                }
            }
            // Apply the execution date-range (manual/custom/schedule/frequency) unless a
            // custom filter already scopes the date field itself, to avoid conflicting bounds.
            if (!filtersTargetDateField) {
                conditions.addAll(dateFilterBuilder.build(dateField, EnumHelper.DateFieldType.valueOf(spec.getDateFieldType()), spec, queryBuilderEngine));
            }
        }
        addMerchantCondition(conditions, spec, merchantId);
//		Bson finalFilter = Filters.and(conditions);
        Bson finalFilter = conditions.isEmpty() ? new Document() : Filters.and(conditions);
        // 2 Resolve PROJECTION (single vs multi)
        Bson projection = resolveProjection(spec, collectionName);
        // 3 Sorting & indexing
        Bson sort = Sorts.ascending(resolveSortField(spec, collectionName));
        Bson hint = null;
        int batchSize = 10000;
        return new RetryableMongoCursor(collection, finalFilter, projection, sort, null, batchSize);
    }

    //    private MongoCursor<Document> getRelationalCursor(MongoClient client, String dbName, ReportSpec spec) {
//        normalizeDateFilters(spec);
//        log.info("Starting relational aggregation | baseCollection={} | reportCode={}", spec.getBaseCollection(), spec.getReportCode());
//        MongoCollection<Document> collection = client.getDatabase(dbName).getCollection(spec.getBaseCollection());
//        List<Bson> pipeline = new ArrayList<>();
//        //  1ï¸ BASE FILTER
//        if (!Boolean.TRUE.equals(spec.getFetchEntireCollection())) {
//            if (Boolean.TRUE.equals(spec.isFiltersRequired()) && spec.getFilters() != null && !spec.getFilters().isEmpty()) {
//                log.info("Applying base dynamic filters");
//                Bson extra = queryBuilderEngine.buildQuery(spec.getFilters());
//                if (extra != null) {
//                    pipeline.add(Aggregates.match(extra));
//                }
//            } else if (spec.getDateFieldName() != null && spec.getDateFieldType() != null) {
//                log.info("Applying base date filter | field={} | type={}", spec.getDateFieldName(), spec.getDateFieldType());
//                List<Bson> dateConditions = dateFilterBuilder.build(spec.getDateFieldName(), EnumHelper.DateFieldType.valueOf(spec.getDateFieldType()), spec, queryBuilderEngine);
//                if (!dateConditions.isEmpty()) {
//                    pipeline.add(Aggregates.match(Filters.and(dateConditions)));
//                }
//            }
//        }
//        // 2ï¸ JOINS
//        if (spec.getJoins() != null && !spec.getJoins().isEmpty()) {
//            log.info("Processing {} joins", spec.getJoins().size());
//            for (JoinConfig join : spec.getJoins()) {
//                log.info("Applying join | fromCollection={} | localField={} | foreignField={} | joinType={}", join.getFromCollection(), join.getLocalField(), join.getForeignField(), join.getJoinType());
//                List<Bson> lookupPipeline = new ArrayList<>();
//                // ðŸ”¹ Equality condition
//                List<Object> exprConditions = new ArrayList<>();
//                exprConditions.add(new Document("$eq", List.of("$" + join.getForeignField(), "$$localValue")));
//                List<Object> andList = new ArrayList<>();
//                // Always include $expr for equality
//                andList.add(new Document("$expr", new Document("$and", exprConditions)));
//                // JOIN DATE FILTER LOGIC
//                if (join.getJoinDateField() != null) {
//                    log.info("Applying join date filter | collection={} | field={} | from={} | to={}", join.getFromCollection(), join.getJoinDateField(), spec, queryBuilderEngine);
//                    List<Bson> joinDateConditions = dateFilterBuilder.build(join.getJoinDateField(), EnumHelper.DateFieldType.valueOf(join.getJoinDateFieldType()), spec, queryBuilderEngine);
//                    for (Bson b : joinDateConditions) {
//                        andList.add(b);
//                    }
//                }
//                // Final match inside lookup
//                lookupPipeline.add(Aggregates.match(new Document("$and", andList)));
//                String alias = join.getAlias();
//                if (alias == null || alias.isBlank()) {
//                    alias = join.getFromCollection();
//                }
//                log.info("alias={}", alias);
//                // ADD LIMIT HERE
//                // Enforce single-match join behavior.
//                // MongoDB $lookup returns an array; if multiple matches exist,
//                // it would multiply base rows during $unwind.
//                // Adding limit(1) guarantees 1:1 join semantics for reporting
//                // and protects against accidental data duplication.
//                lookupPipeline.add(Aggregates.limit(1));
//                // Lookup
//                pipeline.add(Aggregates.lookup(join.getFromCollection(), List.of(new Variable<>("localValue", "$" + join.getLocalField())), lookupPipeline, alias));
//                // Unwind
//                boolean preserve = join.getJoinType() == EnumHelper.JoinType.LEFT;
//                pipeline.add(Aggregates.unwind("$" + join.getAlias(), new UnwindOptions().preserveNullAndEmptyArrays(preserve)));
//                // INNER join null filter
//                if (join.getJoinType() == EnumHelper.JoinType.INNER) {
//                    pipeline.add(Aggregates.match(Filters.ne(join.getAlias(), null)));
//                }
//            }
//        }
//        // 3ï¸ PROJECTION
//        if (spec.getHeaderColumns() != null && !spec.getHeaderColumns().isEmpty()) {
//            log.info("Applying projection | totalColumns={}", spec.getHeaderColumns().size());
//            pipeline.add(Aggregates.project(buildProjection(spec)));
//        }
//        // 4ï¸ SORT
//        pipeline.add(Aggregates.sort(Sorts.ascending(ReportsConstants.MONGO_ID_FIELD)));
//        log.info("Final aggregation pipeline | reportCode={} | stages={}", spec.getReportCode(), pipeline.size());
//        // 5ï¸ EXECUTION
//        log.info("Executing aggregation query | baseCollection={} | batchSize=10000", spec.getBaseCollection());
//        AggregateIterable<Document> result = collection.aggregate(pipeline).allowDiskUse(true).batchSize(10000);
//        log.info("Aggregation cursor created successfully | reportCode={}", spec.getReportCode());
//        return result.iterator();
//    }
    private MongoCursor<Document> getRelationalCursor(MongoClient client, String dbName, ReportSpec spec) {
        return getRelationalCursor(client, dbName, spec, null);
    }

    private MongoCursor<Document> getRelationalCursor(MongoClient client, String dbName, ReportSpec spec,
                                                      String merchantId) {
        normalizeDateFilters(spec);
        log.info("Starting relational aggregation | baseCollection={} | reportCode={}", spec.getBaseCollection(), spec.getReportCode());
        MongoCollection<Document> collection = client.getDatabase(dbName).getCollection(spec.getBaseCollection());
        List<Bson> pipeline = new ArrayList<>();
        // 1ï¸âƒ£ BASE FILTER
        if (!Boolean.TRUE.equals(spec.getFetchEntireCollection())) {
            boolean hasCustomFilters = Boolean.TRUE.equals(spec.isFiltersRequired())
                    && spec.getFilters() != null && !spec.getFilters().isEmpty();
            boolean filtersTargetDateField = hasCustomFilters && spec.getDateFieldName() != null
                    && spec.getFilters().stream().anyMatch(f -> spec.getDateFieldName().equals(f.getFieldName()));
            if (hasCustomFilters) {
                log.info("Applying base dynamic filters");
                Bson extra = queryBuilderEngine.buildQuery(spec.getFilters());
                if (extra != null) {
                    pipeline.add(Aggregates.match(extra));
                }
            }
            // Apply the execution date-range (manual/custom/schedule/frequency) unless a
            // custom filter already scopes the date field itself, to avoid conflicting bounds.
            if (!filtersTargetDateField && spec.getDateFieldName() != null && spec.getDateFieldType() != null) {
                log.info("Applying base date filter | field={} | type={}", spec.getDateFieldName(), spec.getDateFieldType());
                List<Bson> dateConditions = dateFilterBuilder.build(spec.getDateFieldName(), EnumHelper.DateFieldType.valueOf(spec.getDateFieldType()), spec, queryBuilderEngine);
                if (!dateConditions.isEmpty()) {
                    pipeline.add(Aggregates.match(Filters.and(dateConditions)));
                }
            }
        }

        // 2ï¸âƒ£ JOINS
        Bson merchantFilter = buildMerchantFilter(spec, merchantId);
        if (merchantFilter != null) {
            pipeline.add(Aggregates.match(merchantFilter));
        }

        if (spec.getJoins() != null && !spec.getJoins().isEmpty()) {
            log.info("Processing {} joins", spec.getJoins().size());
            for (JoinConfig join : spec.getJoins()) {
                log.info("Applying join | fromCollection={} | localField={} | foreignField={} | joinType={}", join.getFromCollection(), join.getLocalField(), join.getForeignField(), join.getJoinType());
                List<Bson> lookupPipeline = new ArrayList<>();
                // Equality condition
                List<Object> exprConditions = new ArrayList<>();
                exprConditions.add(new Document("$eq", List.of("$" + join.getForeignField(), "$$localValue")));
                List<Object> andList = new ArrayList<>();
                andList.add(new Document("$expr", new Document("$and", exprConditions)));
                // Optional join date filter
                if (join.getJoinDateField() != null) {
                    log.info("Applying join date filter | collection={} | field={}", join.getFromCollection(), join.getJoinDateField());
                    List<Bson> joinDateConditions = dateFilterBuilder.build(join.getJoinDateField(), EnumHelper.DateFieldType.valueOf(join.getJoinDateFieldType()), spec, queryBuilderEngine);
                    for (Bson b : joinDateConditions) {
                        andList.add(b);
                    }
                }
                lookupPipeline.add(Aggregates.match(new Document("$and", andList)));
                // Limit to avoid row multiplication
                lookupPipeline.add(Aggregates.limit(1));
                // Resolve alias
                String alias = join.getAlias();
                if (alias == null || alias.isBlank()) {
                    alias = join.getFromCollection();
                }
                log.info("Resolved join alias={} for collection={}", alias, join.getFromCollection());
                // Lookup
                pipeline.add(Aggregates.lookup(join.getFromCollection(), List.of(new Variable<>("localValue", "$" + join.getLocalField())), lookupPipeline, alias));
                // Unwind
                boolean preserve = join.getJoinType() == EnumHelper.JoinType.LEFT;
                pipeline.add(Aggregates.unwind("$" + alias, new UnwindOptions().preserveNullAndEmptyArrays(preserve)));
                // INNER join filter
                if (join.getJoinType() == EnumHelper.JoinType.INNER) {
                    pipeline.add(Aggregates.match(Filters.ne(alias, null)));
                }
            }
        }
        // 3ï¸âƒ£ PROJECTION
        pipeline.add(Aggregates.project(buildProjection(spec)));
        // 4ï¸âƒ£ SORT
        pipeline.add(Aggregates.sort(Sorts.ascending(resolveRelationalSortField(spec))));
        log.info("Final aggregation pipeline | reportCode={} | stages={}", spec.getReportCode(), pipeline.size());
        // 5ï¸âƒ£ EXECUTION
        log.info("Executing aggregation query | baseCollection={} | batchSize=10000", spec.getBaseCollection());
        AggregateIterable<Document> result = collection.aggregate(pipeline).allowDiskUse(true).batchSize(10000);
        log.info("Aggregation cursor created successfully | reportCode={}", spec.getReportCode());
        return result.iterator();
    }

    private Bson buildProjection(ReportSpec spec) {
        Document projection = new Document();
        List<String> columns = resolveConfiguredColumns(spec);
        log.info("Applying projection | totalColumns={}", columns.size());
        for (String column : columns) {
            String outputKey;
            if (column.contains(".")) {
                // merchant.d001 â†’ merchant_d001
                String safeKey = column.replace(".", "_");
                projection.put(safeKey, "$" + column);
            } else {
                projection.put(column, 1);
            }
        }
        projection.put("_id", 0);
        return projection;
    }

    private String resolveDateField(ReportSpec spec, String collectionName) {
        // Multi collection
        if (spec.getMultiCollectionDateFieldName() != null) {
            String dateField = spec.getMultiCollectionDateFieldName().get(collectionName);
            if (dateField == null) {
                throw new IllegalArgumentException(ReportsConstants.ERR_MONGO_DATE_FIELD_UNDEFINED_PREFIX + collectionName);
            }
            return dateField;
        }
        // Single collection
        if (spec.getDateFieldName() == null) {
            throw new IllegalArgumentException(ReportsConstants.ERR_MONGO_DATE_FIELD_NAME_MISSING);
        }
        return spec.getDateFieldName();
    }

    private String resolveSortField(ReportSpec spec, String collectionName) {
        try {
            return resolveDateField(spec, collectionName);
        } catch (Exception ex) {
            log.warn("Unable to resolve date sort field, falling back to _id | reportCode={} | collection={}",
                    spec.getReportCode(), collectionName);
            return ReportsConstants.MONGO_ID_FIELD;
        }
    }

    private String resolveRelationalSortField(ReportSpec spec) {
        if (spec.getBaseDateFieldName() != null && !spec.getBaseDateFieldName().isBlank()) {
            return spec.getBaseDateFieldName();
        }
        if (spec.getDateFieldName() != null && !spec.getDateFieldName().isBlank()) {
            return spec.getDateFieldName();
        }
        return ReportsConstants.MONGO_ID_FIELD;
    }

    private Bson resolveProjection(ReportSpec spec, String collectionName) {
        return Projections.include(resolveConfiguredColumns(spec, collectionName));
    }

    private List<String> resolveConfiguredColumns(ReportSpec spec, String collectionName) {
        if (spec.getMultiCollectionHeaderColumns() != null) {
            Map<String, String> headers = spec.getMultiCollectionHeaderColumns().get(collectionName);
            return requireColumns(headers == null ? null : headers.keySet(), collectionName);
        }
        return resolveConfiguredColumns(spec);
    }

    private List<String> resolveConfiguredColumns(ReportSpec spec) {
        if (spec.getHeaderColumns() != null && !spec.getHeaderColumns().isEmpty()) {
            return requireColumns(spec.getHeaderColumns(), null);
        }
        if (spec.getCustomizedHeaderColumns() != null && !spec.getCustomizedHeaderColumns().isEmpty()) {
            return requireColumns(spec.getCustomizedHeaderColumns().keySet(), null);
        }
        return requireColumns(null, null);
    }

    private List<String> requireColumns(Iterable<String> columns, String collectionName) {
        Set<String> cleanedColumns = new LinkedHashSet<>();
        if (columns != null) {
            for (String column : columns) {
                if (column != null && !column.isBlank()) {
                    cleanedColumns.add(column);
                }
            }
        }
        if (cleanedColumns.isEmpty()) {
            String scope = collectionName == null || collectionName.isBlank() ? "" : " for collection " + collectionName;
            throw new IllegalArgumentException(ReportsConstants.ERR_REPORT_COLUMNS_REQUIRED + scope);
        }
        return new ArrayList<>(cleanedColumns);
    }

    private boolean validateReportBeforeCursor(MongoClient client, String dbName, String collectionName, ReportSpec spec, SystemConfiguration systemConfig) {
        return validateReportBeforeCursor(client, dbName, collectionName, spec, systemConfig, null);
    }

    private boolean validateReportBeforeCursor(MongoClient client, String dbName, String collectionName,
                                               ReportSpec spec, SystemConfiguration systemConfig, String merchantId) {
        log.info("Report pre-validation started | reportCode={} | format={} | multiCollection={}", spec.getReportCode(), spec.getReportFormat(), spec.isMultiCollection());
        long totalCount;
        if (spec.isMultiCollection()) {
            totalCount = spec.getSourceCollections().stream().mapToLong(c -> {
                long count = countRecords(client, dbName, c, spec, merchantId);
                log.info("Pre-validation count | collection={} | records={}", c, count);
                return count;
            }).sum();
        } else {
            totalCount = countRecords(client, dbName, spec.getSourceCollection(), spec, merchantId);
            log.info("Pre-validation count | collection={} | records={}", spec.getSourceCollection(), totalCount);
        }
        Long maxAllowed;
        log.info("systemConfig.....{}", systemConfig);
        switch (spec.getReportFormat()) {
            case PDF -> maxAllowed = systemConfig.getMaxAllowedRowCountForPdf();
            case XLSX -> maxAllowed = systemConfig.getMaxAllowedRowCountForXLSX();
            default -> maxAllowed = null;
        }
        log.info("Report row count validation | reportCode={} | format={} | totalCount={} | maxAllowed={}", spec.getReportCode(), spec.getReportFormat(), totalCount, maxAllowed);
        if (maxAllowed != null && maxAllowed > 0 && totalCount > maxAllowed) {
            log.warn("Report validation FAILED | reportCode={} | format={} | allowed={} | found={}", spec.getReportCode(), spec.getReportFormat(), maxAllowed, totalCount);
            return false;
        }
        log.info("Report pre-validation PASSED | reportCode={} | format={} | totalCount={}", spec.getReportCode(), spec.getReportFormat(), totalCount);
        return true;
    }

    private long retrieveReportRowCount(MongoClient client, String dbName, String collectionName, ReportSpec spec) {
        return retrieveReportRowCount(client, dbName, collectionName, spec, null);
    }

    private long retrieveReportRowCount(MongoClient client, String dbName, String collectionName, ReportSpec spec,
                                        String merchantId) {
        if (spec.isMultiCollection()) {
            return spec.getSourceCollections().stream().mapToLong(c -> {
                long count = countRecords(client, dbName, c, spec, merchantId);
                log.info("Count retrieval | collection={} | records={}", c, count);
                return count;
            }).sum();
        }
        String sourceCollection = spec.getSourceCollection() != null ? spec.getSourceCollection() : collectionName;
        long totalCount = countRecords(client, dbName, sourceCollection, spec, merchantId);
        log.info("Count retrieval | collection={} | records={}", sourceCollection, totalCount);
        return totalCount;
    }


    public long countRecords(MongoClient client, String dbName, String collectionName, ReportSpec spec) {
        return countRecords(client, dbName, collectionName, spec, null);
    }

    public long countRecords(MongoClient client, String dbName, String collectionName, ReportSpec spec, String merchantId) {
        normalizeDateFilters(spec);
        MongoCollection<Document> collection = client.getDatabase(dbName).getCollection(collectionName);
        List<Bson> conditions = new ArrayList<>();
        // 1ï¸ Resolve date filters (SINGLE SOURCE OF TRUTH)
        String dateField = resolveDateField(spec, collectionName);
        boolean hasCustomFilters = Boolean.TRUE.equals(spec.isFiltersRequired())
                && spec.getFilters() != null && !spec.getFilters().isEmpty();
        boolean filtersTargetDateField = hasCustomFilters
                && spec.getFilters().stream().anyMatch(f -> dateField.equals(f.getFieldName()));
        if (hasCustomFilters) {
            Bson extra = queryBuilderEngine.buildQuery(spec.getFilters());
            if (extra != null) {
                conditions.add(extra);
            }
        }
        // Apply the default date-range filter ONLY when no custom filter already scopes the
        // same date field, to avoid conflicting bounds (mirrors getRecordsCursor /
        // getRelationalCursor so counts match the data actually fetched).
        if (!filtersTargetDateField && !"STRING".equalsIgnoreCase(spec.getDateFieldType())) {
            conditions.addAll(dateFilterBuilder.build(dateField, EnumHelper.DateFieldType.valueOf(spec.getDateFieldType()), spec, queryBuilderEngine));
        }
        addMerchantCondition(conditions, spec, merchantId);
        Bson finalFilter = conditions.isEmpty() ? new Document() : Filters.and(conditions);
        log.info("CountRecords executing | collection={} | dateField={} | dateType={} | hasCustomFilters={} | filtersTargetDateField={} | conditionsCount={}", collectionName, dateField, spec.getDateFieldType(), hasCustomFilters, filtersTargetDateField, conditions.size());
        long count = collection.countDocuments(finalFilter);
        log.info("CountRecords completed | collection={} | totalRecords={}", collectionName, count);
        return count;
    }

    private void addMerchantCondition(List<Bson> conditions, ReportSpec spec, String merchantId) {
        Bson merchantFilter = buildMerchantFilter(spec, merchantId);
        if (merchantFilter != null) {
            conditions.add(merchantFilter);
        }
    }

    private Bson buildMerchantFilter(ReportSpec spec, String merchantId) {
        if (spec == null || !spec.isMerchantSpecific()) {
            return null;
        }
        if (merchantId == null || merchantId.isBlank()) {
            throw new IllegalArgumentException("Merchant-specific Mongo report requires merchantId");
        }
        String value = merchantId.trim();
        return Filters.or(
                Filters.eq("merchantId", value),
                Filters.eq("mid", value),
                Filters.eq("MID", value),
                Filters.eq("merchantNumber", value)
        );
    }

    private Long resolveMaxAllowed(ReportSpec spec, SystemConfiguration systemConfig) {
        return ReportRowLimitResolver.resolveMaxAllowedRows(spec, systemConfig);
    }

    private void normalizeDateFilters(ReportSpec spec) {

        if (spec.getFilters() == null) return;

        for (SearchFilterRequest filter : spec.getFilters()) {

            if (filter.isDateGroup() && filter.getFieldValue() != null) {

                String value = filter.getFieldValue();

                try {
                    if (value.contains("T")) {


                        String correctedDate = value.substring(0, 10);

                        filter.setFieldValue(correctedDate);
                    }

                } catch (Exception e) {
                    log.warn("Failed to normalize date filter value: {}", value);
                }
            }
        }
    }

}
