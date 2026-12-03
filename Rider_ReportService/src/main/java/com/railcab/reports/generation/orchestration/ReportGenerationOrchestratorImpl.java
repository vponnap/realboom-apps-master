package com.railcab.reports.generation.orchestration;

import com.railcab.reports.archival.service.ArchivalLookupService;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.generation.metadata.repository.ReportsMetadataRepository;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.exceptions.ResourceNotFoundException;
import com.railcab.reports.execution.pipeline.ReportExecutionPipeline;
import com.railcab.reports.execution.retry.ReportRetryHandler;
import com.railcab.reports.execution.scheduler.ReportScheduler;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.generation.manual.ManualReportExecutionUseCaseService;
import com.railcab.reports.generation.download.ReportDownloadUseCaseService;
import com.railcab.reports.generation.orchestration.ReportGenerationOrchestrator;
import com.railcab.reports.generation.preview.ReportPreviewGenerator;
import com.railcab.reports.generation.scheduled.ScheduledReportExecutionUseCaseService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;

/**
 * Service implementation that delegates orchestration to
 * pipeline/scheduler/retry handlers.
 */
@Service
@Slf4j
public class ReportGenerationOrchestratorImpl implements ReportGenerationOrchestrator {

	private final ReportsMetadataRepository reportsMetadataRepository;
	private final ReportExecutionPipeline pipeline;
	private final ReportScheduler scheduler;
	private final ReportRetryHandler retryHandler;
	private final ArchivalLookupService archivalLookupService;
	private final ManualReportExecutionUseCaseService manualReportExecutionService;
	private final ReportPreviewGenerator reportPreviewService;
	private final ScheduledReportExecutionUseCaseService scheduledReportExecutionService;
	private final ReportDownloadUseCaseService reportDownloadService;

	public ReportGenerationOrchestratorImpl(ReportsMetadataRepository reportsMetadataRepository,
			@Lazy ReportExecutionPipeline pipeline, @Lazy ReportScheduler scheduler, @Lazy ReportRetryHandler retryHandler,
			ArchivalLookupService archivalLookupService,
			ManualReportExecutionUseCaseService manualReportExecutionService,
			ReportPreviewGenerator reportPreviewService,
			ScheduledReportExecutionUseCaseService scheduledReportExecutionService,
			ReportDownloadUseCaseService reportDownloadService) {
		this.reportsMetadataRepository = reportsMetadataRepository;
		this.pipeline = pipeline;
		this.scheduler = scheduler;
		this.retryHandler = retryHandler;
		this.archivalLookupService = archivalLookupService;
		this.manualReportExecutionService = manualReportExecutionService;
		this.reportPreviewService = reportPreviewService;
		this.scheduledReportExecutionService = scheduledReportExecutionService;
		this.reportDownloadService = reportDownloadService;
	}

	/**
	 * Executes a report job by metadata id.
	 */
	@Override
	public void executeJob(String metadataId) {
		scheduledReportExecutionService.executeJob(metadataId);
	}

	/**
	 * Triggers scheduled reports through the scheduler.
	 */
	@Override
	public java.util.concurrent.CompletableFuture<Void> triggerScheduledReportsAsync() {
		return scheduler.triggerScheduledReportsAsync();
	}

	/**
	 * Delegates execution to the pipeline for a specific report spec.
	 */
	@Override
	public void executeReport(ReportsConfiguration config, ReportSpec spec, String productName, LocalDateTime now,
			boolean skipCronCheck, ReportsMetadata metadata) {
		pipeline.executeReport(config, spec, productName, now, skipCronCheck, metadata);
	}

	/**
	 * Retries a report execution via retry handler.
	 */
	@Override
	public void retryReport(String metadataId) {
		retryHandler.retryReport(metadataId);
	}

	@Override
	public ReportsMetadata getReportsMetadataById(String id) {
		if (!StringUtils.hasText(id)) {
			throw new IllegalArgumentException(ReportsConstants.ERR_JOB_LOG_ID_EMPTY);
		}
		ReportsMetadata reportsMetadata = reportsMetadataRepository.findById(id).orElse(null);
		if (reportsMetadata == null) {
			reportsMetadata = archivalLookupService.findByIdWithFallback(
					ReportsConstants.COLLECTION_REPORTS_METADATA,
					id,
					ReportsMetadata.class);
		}
		if (reportsMetadata == null) {
			throw new ResourceNotFoundException(ReportsConstants.ERR_JOB_LOG_NOT_FOUND_FOR_ID + id);
		}
		return reportsMetadata;
	}

	public ResponseEntity<?> downloadReport(CommonRequestObject reqobj) {
		return reportDownloadService.downloadReport(reqobj);
	}

	@Override
	public ResponseEntity<?> previewS3Report(CommonRequestObject reqobj) {
		return reportDownloadService.previewS3Report(reqobj);
	}

	public ResponseEntity<?> triggerReport(CommonRequestObject reqObj) {
		return manualReportExecutionService.triggerReport(reqObj);
	}

	@Override
	public ResponseEntity<?> triggerPreviewReport(CommonRequestObject reqObj) {
		return reportPreviewService.triggerPreviewReport(reqObj);
	}
}

