package com.railcab.reports.util.report;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

import org.springframework.stereotype.Component;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.util.EnvironmentResolver;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;

import lombok.extern.slf4j.Slf4j;

/**
 * Builds standardized report file names based on spec and environment.
 */
@Component
@Slf4j
public class ReportFileNameBuilder {

	private final EnvironmentResolver environmentResolver;

	public ReportFileNameBuilder(EnvironmentResolver environmentResolver) {
		this.environmentResolver = environmentResolver;
	}
    public String buildReportFileName(ReportSpec spec, String productName) {
        log.info(ReportsConstants.LOG_REPORT_FILENAME_BUILD, spec.getReportFormat());
        try {
            String outputFilename = spec.getOutputFileName();
            if (outputFilename == null || outputFilename.trim().isEmpty()) {
                outputFilename = (spec.getReportCode() != null && !spec.getReportCode().isBlank())
                    ? spec.getReportCode()
                    : "Report";
            }
            String baseFileName = outputFilename.trim().replaceAll("\\s+", "_");
            String merchantId = (spec.getMerchantIds() != null && !spec.getMerchantIds().isEmpty())
                ? spec.getMerchantIds().get(0)
                : null;
            String batchId = spec.getExecutionBatchId();
            String finalName;
            if (Boolean.TRUE.equals(spec.isMerchantSpecific()) && merchantId != null) {
                String merchantSuffix = "_" + sanitizeToken(merchantId);
                if (batchId != null && !batchId.isBlank()) {
                    merchantSuffix += "_" + sanitizeToken(batchId);
                }
                finalName = switch (spec.getReportFormat()) {
                    case CSV -> baseFileName + merchantSuffix + ReportsConstants.CSV_EXTENSION;
                    case XLSX -> baseFileName + merchantSuffix + ReportsConstants.XLSX_EXTENSION;
                    case PDF -> baseFileName + merchantSuffix + ReportsConstants.PDF_EXTENSION;
                };
            } else {

                finalName = switch (spec.getReportFormat()) {
                    case CSV -> baseFileName + ReportsConstants.CSV_EXTENSION;
                    case XLSX -> baseFileName + ReportsConstants.XLSX_EXTENSION;
                    case PDF -> baseFileName + ReportsConstants.PDF_EXTENSION;
                };
            }
            log.info(ReportsConstants.LOG_REPORT_FILENAME_GENERATED, finalName);
            return finalName;
        } catch (Exception e) {
            log.error(ReportsConstants.LOG_REPORT_FILENAME_BUILD_FAILED, e.getMessage(), e);
            throw e;
        }
    }

    private String sanitizeToken(String value) {
        return value.trim().replaceAll("[^A-Za-z0-9._-]", "_");
    }
}
