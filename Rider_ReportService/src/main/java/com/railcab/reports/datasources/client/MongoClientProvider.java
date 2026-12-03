package com.railcab.reports.datasources.client;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletionException;

import lombok.extern.slf4j.Slf4j;
import org.bson.Document;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import com.mongodb.client.MongoCursor;
import com.railcab.reports.constants.EnumHelper.DatabaseProvidersEnum;
import com.railcab.reports.constants.EnumHelper.OperationsEnum;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.datasources.factory.UnifiedDataSourceClient;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.datasources.model.DatabaseConfig;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.datasources.mongo.operation.MongoUtil;
import com.railcab.reports.util.report.UnifiedDataIterator;

@Component
@Lazy
@Slf4j
public class MongoClientProvider implements UnifiedDataSourceClient {

    private final MongoUtil mongoUtil;

    public MongoClientProvider(MongoUtil mongoUtil) {
        this.mongoUtil = mongoUtil;
    }

    @Override
    public DatabaseProvidersEnum type() {
        return DatabaseProvidersEnum.MONGO;
    }

    @Override
    public CommonResponseObject rowDataValidation(SystemConfiguration config, ReportSpec spec, String merchantId) {
        validateMerchantContext(spec, merchantId);
        log.info("Row data validation started | reportCode={} | multiCollection={} | collections={}", spec.getReportCode(), spec.isMultiCollection(), spec.isMultiCollection() ? spec.getSourceCollections() : spec.getSourceCollection());
        CommonResponseObject resp = null;
        if (spec.isMultiCollection()) {
            for (String collection : spec.getSourceCollections()) {
                log.info("Row data validation initiated | reportCode={} | collection={}", spec.getReportCode(), collection);
                try {
                    resp = mongoUtil.testConnectionAsync(config.getDatabaseConfig(), OperationsEnum.COUNT_VALIDATION, collection, spec, config, merchantId).join();
                    if (resp != null && resp.isSuccess()) {
                        log.info("Row data validation PASSED | reportCode={} | collection={}", spec.getReportCode(), collection);
                    } else {
                        log.warn("Row data validation FAILED | reportCode={} | collection={} | message={}", spec.getReportCode(), collection, resp != null ? resp.getMessage() : "null response");
                        return resp; // stop immediately on first failure
                    }
                } catch (CompletionException ce) {
                    Throwable cause = ce.getCause();
                    log.error("Row data validation ERROR | reportCode={} | collection={}", spec.getReportCode(), collection, cause);
                    throw ce; // propagate up
                }
            }
        } else {
            log.info("Row data validation skipped (single collection logic not implemented yet) | reportCode={}", spec.getReportCode());
            resp = mongoUtil.testConnectionAsync(config.getDatabaseConfig(), OperationsEnum.COUNT_VALIDATION, spec.getSourceCollection(), spec, config, merchantId).join();
        }
        log.info("Row data validation completed | reportCode={} | finalStatus={}", spec.getReportCode(), resp != null && resp.isSuccess() ? "SUCCESS" : "FAILED");
        log.info("resp..........Mongo.{}",resp);
        return resp;
    }

    @Override
    public CommonResponseObject retrieveRowCount(SystemConfiguration config, ReportSpec spec, String merchantId) {
        validateMerchantContext(spec, merchantId);
        String collection = spec.isMultiCollection() && spec.getSourceCollections() != null && !spec.getSourceCollections().isEmpty()
                ? spec.getSourceCollections().get(0)
                : spec.getSourceCollection();
        log.info("Row count retrieval started | reportCode={} | multiCollection={} | collections={}",
                spec.getReportCode(), spec.isMultiCollection(),
                spec.isMultiCollection() ? spec.getSourceCollections() : spec.getSourceCollection());
        return mongoUtil.testConnectionAsync(config.getDatabaseConfig(), OperationsEnum.COUNT_RETRIEVAL, collection, spec, config, merchantId).join();
    }


    @Override
    public UnifiedDataIterator fetchData(SystemConfiguration config, ReportSpec spec,String merchantId) {
        validateMerchantContext(spec, merchantId);
        if (spec.isMultiCollection()) {
            Map<String, MongoCursor<Document>> cursorMap = new LinkedHashMap<>();
            for (String collection : spec.getSourceCollections()) {
                CommonResponseObject resp = mongoUtil.testConnectionAsync(config.getDatabaseConfig(), OperationsEnum.DATA, collection, spec, config, merchantId).join();
                cursorMap.put(collection, extractCursor(resp, collection));
            }
            return UnifiedDataIterator.multi(cursorMap);
        }
        String collection = spec.getSourceCollection();
        CommonResponseObject resp = mongoUtil.testConnectionAsync(config.getDatabaseConfig(), OperationsEnum.DATA, collection, spec, config, merchantId).join();
        return UnifiedDataIterator.single(extractCursor(resp, collection));
    }

    @SuppressWarnings("unchecked")
    private MongoCursor<Document> extractCursor(CommonResponseObject resp, String collection) {
        if (resp == null) {
            throw new IllegalStateException(ReportsConstants.USER_MSG_DATA_SOURCE_DOWN);
        }
        if (!resp.isSuccess()) {
            throw new IllegalStateException(resp.getMessage() != null ? resp.getMessage() : ReportsConstants.USER_MSG_DATA_SOURCE_DOWN);
        }
        Object responseObject = resp.getResponseObject();
        if (responseObject instanceof MongoCursor<?>) {
            return (MongoCursor<Document>) responseObject;
        }
        throw new IllegalStateException("Expected Mongo cursor for collection " + collection + " but got "
                + (responseObject == null ? "null" : responseObject.getClass().getName()));
    }

    private void validateMerchantContext(ReportSpec spec, String merchantId) {
        if (spec != null && spec.isMerchantSpecific() && (merchantId == null || merchantId.isBlank())) {
            throw new IllegalArgumentException("Merchant-specific Mongo report requires merchantId");
        }
    }

    @Override
    public CommonResponseObject fetchCollectionsData(DatabaseConfig databaseConfig, OperationsEnum operation) {
        return mongoUtil.testConnectionAsync(databaseConfig, OperationsEnum.COLLECTIONS, null, null, null).join();
    }

    @Override
    public CommonResponseObject fetchFieldsData(DatabaseConfig databaseConfig, OperationsEnum operation, String collectionName) {
        return mongoUtil.testConnectionAsync(databaseConfig, OperationsEnum.FIELDS, collectionName, null, null).join();
    }

    @Override
    public CommonResponseObject TestData(DatabaseConfig databaseConfig, OperationsEnum operation, ReportSpec spec, String merchantId) {

        return mongoUtil.testConnectionAsync(databaseConfig, OperationsEnum.TEST, null, null, null).join();
    }

}
