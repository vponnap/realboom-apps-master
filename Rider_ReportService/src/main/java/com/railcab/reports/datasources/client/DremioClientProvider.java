package com.railcab.reports.datasources.client;

import java.time.Instant;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletionException;

import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.railcab.reports.constants.EnumHelper.DatabaseProvidersEnum;
import com.railcab.reports.constants.EnumHelper.OperationsEnum;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.datasources.factory.UnifiedDataSourceClient;
import com.railcab.reports.datasources.dremio.cursor.DremioResultCursor;
import com.railcab.reports.datasources.dremio.operation.DremioUtil;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.datasources.exception.DataSourceException;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.datasources.model.DatabaseConfig;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.util.report.ReportRowLimitResolver;
import com.railcab.reports.util.report.UnifiedDataIterator;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@Lazy
@RequiredArgsConstructor
@Slf4j
public class DremioClientProvider implements UnifiedDataSourceClient {

    private static final ObjectMapper MAPPER = new ObjectMapper().registerModule(new JavaTimeModule()).disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    private final DremioUtil dremioUtil;

    @Override
    public UnifiedDataIterator fetchData(SystemConfiguration config, ReportSpec spec, String merchantId) {
        validateMerchantContext(spec, merchantId);
        // ---------------- MULTI DATASET ----------------
        if (spec.isMultiCollection()) {
            Map<String, Iterator<Map<String, Object>>> iteratorMap = new LinkedHashMap<>();
            for (String dataset : spec.getSourceCollections()) {
                CommonResponseObject resp = dremioUtil.fetchCursorAsync(config.getDatabaseConfig(), spec,merchantId).join();
                ensureSuccessfulCursorResponse(resp, dataset);
                iteratorMap.put(dataset, (Iterator<Map<String, Object>>) resp.getResponseObject());
            }
            return UnifiedDataIterator.multiIterators(iteratorMap);
        }
        // ---------------- SINGLE DATASET ----------------
        CommonResponseObject resp = dremioUtil.fetchCursorAsync(config.getDatabaseConfig(), spec, merchantId).join();
        ensureSuccessfulCursorResponse(resp, spec.getSourceCollection());
        return UnifiedDataIterator.single((DremioResultCursor) resp.getResponseObject());
    }

    private void ensureSuccessfulCursorResponse(CommonResponseObject resp, String dataset) {
        if (resp == null) {
            throw new DataSourceException(ReportsConstants.USER_MSG_DATA_SOURCE_DOWN, ReportsConstants.USER_CODE_DATA_SOURCE_DOWN);
        }

        if (!resp.isSuccess()) {
            String failureCode = extractFailureCode(resp);
            String message = resolveFailureMessage(resp, failureCode, dataset);
            throw new DataSourceException(message, failureCode);
        }
    }

    private String extractFailureCode(CommonResponseObject resp) {
        if (resp.getResponseObject() instanceof Map<?, ?> map) {
            Object code = map.get(ReportsConstants.KEY_FAILURE_CODE);
            if (code instanceof String codeStr && !codeStr.isBlank()) {
                return codeStr;
            }
        }
        return ReportsConstants.USER_CODE_DATA_SOURCE_DOWN;
    }

    private String resolveFailureMessage(CommonResponseObject resp, String failureCode, String dataset) {
        if (ReportsConstants.USER_CODE_DATA_SOURCE_DOWN.equals(failureCode)) {
            return ReportsConstants.USER_MSG_DATA_SOURCE_DOWN;
        }
        if (resp.getMessage() != null && !resp.getMessage().isBlank()) {
            return resp.getMessage();
        }
        return ReportsConstants.ERR_DREMIO_CURSOR_FETCH_PREFIX + dataset;
    }

    @Override
    public CommonResponseObject fetchCollectionsData(DatabaseConfig databaseConfig, OperationsEnum operation) {
        CommonResponseObject resp = dremioUtil.testConnectionAsync(databaseConfig, OperationsEnum.COLLECTIONS, null, null).join();
        return resp;
    }

    @Override
    public CommonResponseObject fetchFieldsData(DatabaseConfig databaseConfig, OperationsEnum operation, String collectionName) {
        CommonResponseObject resp = dremioUtil.testConnectionAsync(databaseConfig, OperationsEnum.FIELDS, collectionName, null).join();
        return resp;
    }

    @Override
    public DatabaseProvidersEnum type() {
        return DatabaseProvidersEnum.DREMIO;
    }

    @Override
    public CommonResponseObject rowDataValidation(SystemConfiguration config, ReportSpec spec,String merchantId) {
        validateMerchantContext(spec, merchantId);
        log.info("Row data validation started | reportCode={} | multiCollection={} | collections={}", spec.getReportCode(), spec.isMultiCollection(), spec.isMultiCollection() ? spec.getSourceCollections() : spec.getSourceCollection());
        CommonResponseObject resp = null;
        if (spec.isMultiCollection()) {
            for (String dataset : spec.getSourceCollections()) {
                log.info("Row data validation initiated | reportCode={} | dataset={}", spec.getReportCode(), dataset);
                try {
                    resp = dremioUtil.testConnectionData(config.getDatabaseConfig(), OperationsEnum.COUNT_VALIDATION, dataset, spec,merchantId).join();
                    if (resp != null && resp.isSuccess()) {
                        log.info("Row data validation PASSED | reportCode={} | dataset={}", spec.getReportCode(), dataset);
                    } else {
                        log.warn("Row data validation FAILED | reportCode={} | dataset={} | message={}", spec.getReportCode(), dataset, resp != null ? resp.getMessage() : "null response");
                        return resp; // stop immediately on first failure
                    }
                } catch (CompletionException ce) {
                    Throwable cause = ce.getCause();
                    log.error("Row data validation ERROR | reportCode={} | dataset={}", spec.getReportCode(), dataset, cause);
                    throw ce; // propagate up
                }
            }
        } else {
            log.info("Row data validation for single dataset | reportCode={} | dataset={}", spec.getReportCode(), spec.getSourceCollection());
            try {
                resp = dremioUtil.testConnectionData(config.getDatabaseConfig(), OperationsEnum.COUNT_VALIDATION, spec.getSourceCollection(), spec,merchantId).join();
            } catch (CompletionException ce) {
                Throwable cause = ce.getCause();
                log.error("Row data validation ERROR | reportCode={} | dataset={}", spec.getReportCode(), spec.getSourceCollection(), cause);
                throw ce;
            }
        }
        log.info("Row data validation completed | reportCode={} | finalStatus={}", spec.getReportCode(), resp != null && resp.isSuccess() ? "SUCCESS" : "FAILED");
        log.info("resp..........Dremio.{}", resp);
        return resp;
    }

    @Override
    public CommonResponseObject retrieveRowCount(SystemConfiguration config, ReportSpec spec,String merchantId) {
        validateMerchantContext(spec, merchantId);
        log.info("Row count retrieval started | reportCode={} | multiCollection={} | collections={}",
                spec.getReportCode(), spec.isMultiCollection(),
                spec.isMultiCollection() ? spec.getSourceCollections() : spec.getSourceCollection());
        long totalCount = 0L;
        if (spec.isMultiCollection()) {
            for (String dataset : spec.getSourceCollections()) {
                CommonResponseObject resp = dremioUtil.retrieveRowCount(config.getDatabaseConfig(), dataset, spec, merchantId).join();
                if (resp == null || !resp.isSuccess()) {
                    return resp;
                }
                totalCount += extractFoundCount(resp);
            }
        } else {
            CommonResponseObject resp = dremioUtil.retrieveRowCount(config.getDatabaseConfig(), spec.getSourceCollection(), spec, merchantId).join();
            if (resp == null || !resp.isSuccess()) {
                return resp;
            }
            totalCount = extractFoundCount(resp);
        }
        Map<String, Object> response = new HashMap<>();
        response.put("found", totalCount);
        response.put("allowed", resolveMaxAllowed(config, spec));
        return new CommonResponseObject(true, "Count retrieval successful", response, 200, Instant.now());
    }

    private long extractFoundCount(CommonResponseObject response) {
        if (response.getResponseObject() instanceof Map<?, ?> map) {
            Object found = map.get("found");
            if (found instanceof Number number) {
                return number.longValue();
            }
        }
        return 0L;
    }

    private Long resolveMaxAllowed(SystemConfiguration config, ReportSpec spec) {
        return ReportRowLimitResolver.resolveMaxAllowedRows(spec, config);
    }

    private void validateMerchantContext(ReportSpec spec, String merchantId) {
        if (spec != null && spec.isMerchantSpecific() && (merchantId == null || merchantId.isBlank())) {
            throw new IllegalArgumentException("Merchant-specific Dremio report requires merchantId");
        }
    }

    @Override
    public CommonResponseObject TestData(DatabaseConfig databaseConfig, OperationsEnum operation, ReportSpec spec, String merchantId) {
        CommonResponseObject resp = dremioUtil.testConnectionAsync(databaseConfig, OperationsEnum.TEST, null, null).join();
        return resp;
    }
}
