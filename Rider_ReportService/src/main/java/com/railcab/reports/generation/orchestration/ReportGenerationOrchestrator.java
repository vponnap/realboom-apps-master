package com.railcab.reports.generation.orchestration;

import java.time.LocalDateTime;
import java.util.concurrent.CompletableFuture;

import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.setup.audit.model.AuditLogEntry;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import org.springframework.http.ResponseEntity;

/**
 * Orchestrates report generation flows (schedule, manual, retry) as a single entry point.
 */
public interface ReportGenerationOrchestrator {
    /**
     * Executes a single report job by metadata id.
     */
    void executeJob(String metadataId);

    /**
     * Triggers scheduled report execution asynchronously.
     */
    CompletableFuture<Void> triggerScheduledReportsAsync();

    /**
     * Runs the report execution pipeline for a specific spec.
     */
    void executeReport(ReportsConfiguration config, ReportSpec spec, String productName,
            LocalDateTime now, boolean skipCronCheck, ReportsMetadata metadata);

    /**
     * Retries a failed report execution by metadata id.
     */
    void retryReport(String metadataId);

    /**
     * Retrieves the {@link ReportsMetadata} associated with the given identifier.
     *
     * <p>This method fetches the report metadata configuration using the provided
     * unique ID. It is typically used to load report definitions, configuration
     * details, or audit-related information required during report execution
     * or analysis.</p>
     *
     * @param id the unique identifier of the report metadata
     * @return the corresponding {@link ReportsMetadata} if found
     * @throws IllegalArgumentException if the given id is null or empty
     */
    ReportsMetadata getReportsMetadataById(String id);


    ResponseEntity<?> downloadReport(CommonRequestObject reqobj);

    ResponseEntity<?> previewS3Report(CommonRequestObject reqobj);

    ResponseEntity<?> triggerReport(CommonRequestObject reqObj);

    ResponseEntity<?> triggerPreviewReport(CommonRequestObject reqObj);
}

