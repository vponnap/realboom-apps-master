package com.railcab.reports.generation.writer;

import com.railcab.reports.generation.dto.InMemoryReportResult;
import com.railcab.reports.generation.dto.ReportExecutionResult;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.util.report.UnifiedDataIterator;

/**
 * Generates report files and in-memory previews from iterators.
 */
public interface ReportFileGenerator {
    /**
     * Generates a report and returns execution details.
     */
    ReportExecutionResult generateReportSync(UnifiedDataIterator dataSource, SystemConfiguration config,
            ReportSpec spec, String filename, ReportsMetadata metadata, String productName) throws Exception;

    ReportExecutionResult generateReportChunkSync(UnifiedDataIterator dataSource, SystemConfiguration config,
            ReportSpec spec, String filename, ReportsMetadata metadata, String productName, long maxRecords,
            boolean closeDataSource) throws Exception;

    /**
     * Generates an in-memory preview of a report.
     */
    InMemoryReportResult generatePreviewReportInMemory(UnifiedDataIterator dataSource, SystemConfiguration config,
            ReportSpec spec, String filename, ReportsMetadata metadata) throws Exception;
}
