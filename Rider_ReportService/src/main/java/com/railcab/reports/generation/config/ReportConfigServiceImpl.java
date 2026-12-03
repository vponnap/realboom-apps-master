package com.railcab.reports.generation.config;

import java.util.Objects;

import com.railcab.reports.constants.EnumHelper;
import com.railcab.reports.configuration.cache.CacheNames;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.setup.reportsconfig.model.ReportSpecHistory;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.setup.reportsconfig.repository.ReportSpecHistoryRepository;
import com.railcab.reports.setup.reportsconfig.repository.ReportsConfigurationRepository;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.systemconfig.repository.SystemConfigurationRepository;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.generation.config.ReportConfigService;

import lombok.extern.slf4j.Slf4j;

/**
 * Loads system configuration and report specs from storage.
 */
@Service
@Slf4j
@Transactional(readOnly = true)
public class ReportConfigServiceImpl implements ReportConfigService {

    private final ReportsConfigurationRepository reportsConfigurationRepository;
    private final SystemConfigurationRepository systemConfigurationRepository;
    private final ReportSpecHistoryRepository reportSpecHistoryRepository;

    public ReportConfigServiceImpl(ReportsConfigurationRepository reportsConfigurationRepository,
            SystemConfigurationRepository systemConfigurationRepository,
            ReportSpecHistoryRepository reportSpecHistoryRepository) {
        this.reportsConfigurationRepository = reportsConfigurationRepository;
        this.systemConfigurationRepository = systemConfigurationRepository;
        this.reportSpecHistoryRepository = reportSpecHistoryRepository;
    }

    /**
     * Loads system configuration for a product.
     */
    @Override
    @Cacheable(cacheNames = CacheNames.SYSTEM_CONFIG_BY_PRODUCT, key = "T(com.railcab.reports.tenant.TenantContext).requireTenantId() + ':' + #productName", unless = "#result == null")
    public SystemConfiguration fetchSystemConfig(String productName) {
        log.info(ReportsConstants.LOG_FETCH_SYSTEM_CONFIG, productName);
        try {
            SystemConfiguration config = systemConfigurationRepository.findByProductName(productName).orElse(null);
            if (config == null) {
                log.warn(ReportsConstants.LOG_NO_SYSTEM_CONFIG, productName);
            } else {
                log.debug(ReportsConstants.LOG_SYSTEM_CONFIG_FETCHED, productName,
                        config.getId());
            }
            return config;
        } catch (Exception e) {
            log.error(ReportsConstants.LOG_SYSTEM_CONFIG_FETCH_FAILED, productName, e.getMessage(),
                    e);
            throw e;
        }
    }

    /**
     * Loads report configuration for a product.
     */
    @Override
   // @Cacheable(cacheNames = CacheNames.REPORT_CONFIG_BY_PRODUCT, key = "T(com.railcab.reports.tenant.TenantContext).requireTenantId() + ':' + #productName", unless = "#result == null")
    public ReportsConfiguration loadConfig(String productName) {
        ReportsConfiguration config = reportsConfigurationRepository.findByProductName(productName).orElse(null);
        if (config == null) {
            throw new IllegalStateException(ReportsConstants.ERR_REPORTS_CONFIG_NOT_FOUND + productName);
        }
        return config;
    }

    /**
     * Loads report spec by code and version, with history fallback.
     */
    @Override
    public ReportSpec loadSpec(String reportCode, Integer version, String productName) {
        ReportsConfiguration config = reportsConfigurationRepository
                .findByProductNameAndReportCode(productName, reportCode).orElse(null);
        if (config == null || config.getReportSpecifications() == null) {
            throw new IllegalStateException(ReportsConstants.ERR_NO_ACTIVE_REPORT_CONFIG);
        }
        for (ReportSpec spec : config.getReportSpecifications()) {
            if (spec.getReportCode().equals(reportCode) && Objects.equals(resolveVersion(spec), version)) {
                if (spec.getVersion() == null) {
                    spec.setVersion(ReportsConstants.DEFAULT_VERSION);
                }
                return spec;
            }
        }
        ReportSpecHistory history = reportSpecHistoryRepository
                .findByReportCodeAndProductNameAndVersion(reportCode, productName, version).orElse(null);
        if (history == null) {
            throw new IllegalStateException(
                    ReportsConstants.ERR_REPORT_SPEC_HISTORY_NOT_FOUND.formatted(reportCode, version));
        }
        try {
            return new ObjectMapper().readValue(history.getSnapshotJson(), ReportSpec.class);
        } catch (Exception e) {
            throw new IllegalStateException(ReportsConstants.ERR_REPORT_SPEC_HISTORY_RESTORE, e);
        }
    }

    private Integer resolveVersion(ReportSpec spec) {
        return spec.getVersion() == null ? ReportsConstants.DEFAULT_VERSION : spec.getVersion();
    }

    /**
     * Finds a report spec by output file name for a product.
     */
    @Override
    public ReportSpec loadSpecFromConfiguration(String productName, String outputFileName) {
        log.info(ReportsConstants.LOG_LOAD_REPORTSPEC, productName,
                outputFileName);
        try {
            ReportsConfiguration config = reportsConfigurationRepository
                    .findByProductNameAndOutputFileName(productName, outputFileName).orElse(null);
            if (config == null) {
                log.info(ReportsConstants.LOG_NO_REPORTS_CONFIG,
                        productName, outputFileName);
                return null;
            }
            if (config.getReportSpecifications() == null || config.getReportSpecifications().isEmpty()) {
                log.info(ReportsConstants.LOG_NO_REPORT_SPECS,
                        productName);
                return null;
            }
            log.info(ReportsConstants.LOG_REPORT_SPECS_FOUND,
                    config.getReportSpecifications().size(), productName, outputFileName);
            ReportSpec spec = config.getReportSpecifications().stream()
                    .filter(s -> s.getOutputFileName().equals(outputFileName)).findFirst().orElse(null);
            if (spec == null) {
                log.info(ReportsConstants.LOG_REPORTSPEC_NOT_FOUND, productName,
                        outputFileName);
            } else {
                // Default reportType if frontend is not sending it
                if (spec.getReportType() == null) {
                    log.warn("reportType is null for report {}. Defaulting to GENERAL", outputFileName);
                    spec.setReportType(EnumHelper.ReportTypeEnum.GENERAL);
                }
                if (spec.getDataSourceType() == null) {
                    log.warn("dataSourceType is null for report {}. Defaulting to DREMIO", outputFileName);
                    spec.setDataSourceType(EnumHelper.DataSourceType.DREMIO);
                }
                log.info(ReportsConstants.LOG_REPORTSPEC_LOADED,
                        outputFileName, spec.getCronExpression(), spec.getReportFrequency());
            }
            return spec;
        } catch (Exception e) {
            log.info(ReportsConstants.LOG_REPORTSPEC_LOAD_FAILED, productName,
                    outputFileName, e.getMessage(), e);
            throw e;
        }
    }
}
