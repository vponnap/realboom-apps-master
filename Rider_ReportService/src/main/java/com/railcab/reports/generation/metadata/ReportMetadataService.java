package com.railcab.reports.generation.metadata;

import java.nio.file.Path;
import java.time.Instant;

import com.railcab.reports.execution.tracking.ReportExecutionTracker;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;

/**
 * Creates and updates report metadata and execution stats.
 */
public interface ReportMetadataService {
    /**
     * Creates and persists initial report metadata.
     */
    ReportsMetadata createMetadataRecord(ReportSpec spec, String productName, String fileName, String triggeredBy, String merchantId);

    /**
     * Persists execution steps and duration.
     */
    void persistExecution(ReportsMetadata metadata, ReportExecutionTracker tracker, Instant pipelineStart);

    /**
     * Marks a report execution as failed with a reason.
     */
    void failAndReturn(ReportsMetadata metadata, ReportSpec spec, String productName, String reason);

    /**
     * Updates execution stats for a successful run.
     */
    ReportSpec markExecutionSuccess(ReportSpec schedule);

    /**
     * Updates execution stats for a failed run.
     */
    ReportSpec markExecutionFailure(ReportSpec schedule);

    /**
     * Persists updated report spec stats to configuration.
     */
    void saveUpdatedSpecToConfiguration(ReportSpec updatedSpec, String productName);

    /**
     * Deletes a temporary file if present.
     */
    void deleteTempFileSafely(Path path);

    /**
     * Throws if cancellation was requested.
     */
    void checkCancellation(ReportsMetadata metadata);
}

