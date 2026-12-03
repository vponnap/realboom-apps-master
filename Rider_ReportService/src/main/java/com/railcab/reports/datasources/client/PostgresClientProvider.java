package com.railcab.reports.datasources.client;

import java.time.Instant;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import com.railcab.reports.constants.EnumHelper.DatabaseProvidersEnum;
import com.railcab.reports.constants.EnumHelper.OperationsEnum;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.datasources.exception.DataSourceException;
import com.railcab.reports.datasources.factory.UnifiedDataSourceClient;
import com.railcab.reports.datasources.model.DatabaseConfig;
import com.railcab.reports.datasources.postgres.PostgresConstants;
import com.railcab.reports.datasources.postgres.cursor.PostgresResultCursor;
import com.railcab.reports.datasources.postgres.operation.PostgresUtil;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.util.report.ReportRowLimitResolver;
import com.railcab.reports.util.report.UnifiedDataIterator;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Report data source backed by a PostgreSQL database. The system configuration's {@code databaseUri} holds the JDBC URL,
 * {@code username}/{@code password} the credentials, {@code source} the schema (default {@code public}) and
 * {@code useEncryption} turns on TLS. Source collections are table or view names.
 */
@Component
@Lazy
@RequiredArgsConstructor
@Slf4j
public class PostgresClientProvider implements UnifiedDataSourceClient {

    private final PostgresUtil postgresUtil;

    @Override
    public DatabaseProvidersEnum type() {
        return DatabaseProvidersEnum.POSTGRES;
    }

    @Override
    public UnifiedDataIterator fetchData(SystemConfiguration config, ReportSpec spec, String merchantId) {
        validateMerchantContext(spec, merchantId);
        if (spec.isMultiCollection()) {
            Map<String, Iterator<Map<String, Object>>> iterators = new LinkedHashMap<>();
            try {
                for (String table : spec.getSourceCollections()) {
                    iterators.put(table, openCursor(config, spec, table, merchantId));
                }
            } catch (RuntimeException ex) {
                iterators.values().forEach(this::closeQuietly);
                throw ex;
            }
            return UnifiedDataIterator.multiIterators(iterators);
        }
        return UnifiedDataIterator.single(openCursor(config, spec, resolveTable(spec), merchantId));
    }

    private PostgresResultCursor openCursor(SystemConfiguration config, ReportSpec spec, String table,
            String merchantId) {
        CommonResponseObject resp = postgresUtil.fetchCursor(config.getDatabaseConfig(), spec, table, merchantId);
        if (resp == null) {
            throw new DataSourceException(ReportsConstants.USER_MSG_DATA_SOURCE_DOWN,
                    ReportsConstants.USER_CODE_DATA_SOURCE_DOWN);
        }
        if (!resp.isSuccess()) {
            String code = extractFailureCode(resp);
            throw new DataSourceException(resolveFailureMessage(resp, code, table), code);
        }
        return (PostgresResultCursor) resp.getResponseObject();
    }

    @Override
    public CommonResponseObject rowDataValidation(SystemConfiguration config, ReportSpec spec, String merchantId) {
        validateMerchantContext(spec, merchantId);
        CommonResponseObject resp = null;
        for (String table : tablesOf(spec)) {
            resp = postgresUtil.validateRowCount(config.getDatabaseConfig(), table, spec, merchantId);
            if (resp == null || !resp.isSuccess()) {
                log.warn("Row data validation FAILED | reportCode={} | table={}", spec.getReportCode(), table);
                return resp; // stop on the first failing table
            }
        }
        return resp;
    }

    @Override
    public CommonResponseObject retrieveRowCount(SystemConfiguration config, ReportSpec spec, String merchantId) {
        validateMerchantContext(spec, merchantId);
        long total = 0L;
        for (String table : tablesOf(spec)) {
            CommonResponseObject resp = postgresUtil.retrieveRowCount(config.getDatabaseConfig(), table, spec,
                    merchantId);
            if (resp == null || !resp.isSuccess()) {
                return resp;
            }
            total += extractFoundCount(resp);
        }
        Map<String, Object> response = new HashMap<>();
        response.put(PostgresConstants.KEY_FOUND, total);
        response.put(PostgresConstants.KEY_ALLOWED, ReportRowLimitResolver.resolveMaxAllowedRows(spec, config));
        return new CommonResponseObject(true, PostgresConstants.MSG_COUNT_OK, response, 200, Instant.now());
    }

    @Override
    public CommonResponseObject fetchCollectionsData(DatabaseConfig databaseConfig, OperationsEnum operation) {
        return postgresUtil.fetchTables(databaseConfig);
    }

    @Override
    public CommonResponseObject fetchFieldsData(DatabaseConfig databaseConfig, OperationsEnum operation,
            String collectionName) {
        return postgresUtil.fetchColumns(databaseConfig, collectionName);
    }

    @Override
    public CommonResponseObject TestData(DatabaseConfig databaseConfig, OperationsEnum operation, ReportSpec spec,
            String merchantId) {
        return postgresUtil.testConnection(databaseConfig);
    }

    // ------------------------------------------------------------------ helpers

    private Iterable<String> tablesOf(ReportSpec spec) {
        return spec.isMultiCollection() ? spec.getSourceCollections() : java.util.List.of(resolveTable(spec));
    }

    /** A view-backed report reads the view; otherwise the source collection. */
    private String resolveTable(ReportSpec spec) {
        return spec.isView() ? spec.getViewName() : spec.getSourceCollection();
    }

    private void validateMerchantContext(ReportSpec spec, String merchantId) {
        if (spec != null && spec.isMerchantSpecific() && (merchantId == null || merchantId.isBlank())) {
            throw new IllegalArgumentException(PostgresConstants.MSG_MERCHANT_REQUIRED);
        }
    }

    private String extractFailureCode(CommonResponseObject resp) {
        if (resp.getResponseObject() instanceof Map<?, ?> map
                && map.get(ReportsConstants.KEY_FAILURE_CODE) instanceof String code && !code.isBlank()) {
            return code;
        }
        return ReportsConstants.USER_CODE_DATA_SOURCE_DOWN;
    }

    private String resolveFailureMessage(CommonResponseObject resp, String code, String table) {
        if (ReportsConstants.USER_CODE_DATA_SOURCE_DOWN.equals(code)) {
            return ReportsConstants.USER_MSG_DATA_SOURCE_DOWN;
        }
        if (resp.getMessage() != null && !resp.getMessage().isBlank()) {
            return resp.getMessage();
        }
        return PostgresConstants.ERR_CURSOR_FETCH_PREFIX + table;
    }

    private long extractFoundCount(CommonResponseObject response) {
        if (response.getResponseObject() instanceof Map<?, ?> map
                && map.get(PostgresConstants.KEY_FOUND) instanceof Number number) {
            return number.longValue();
        }
        return 0L;
    }

    private void closeQuietly(Iterator<Map<String, Object>> iterator) {
        if (iterator instanceof AutoCloseable closeable) {
            try {
                closeable.close();
            } catch (Exception ignored) {
                // best-effort cleanup while propagating the original failure
            }
        }
    }
}
