package com.railcab.reports.generation.manual;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.constants.EnumHelper;
import com.railcab.reports.constants.EnumHelper.FileStatusEnum;
import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.constants.EnumHelper.ReportExecutionMode;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.generation.delivery.dto.DeliveryResult;
import com.railcab.reports.domain.events.ReportDomainEventPublisher;
import com.railcab.reports.exceptions.BadRequestException;
import com.railcab.reports.execution.command.ReportExecutionCommand;
import com.railcab.reports.execution.command.ReportExecutionCommandRunner;
import com.railcab.reports.execution.tracking.ReportExecutionTracker;
import com.railcab.reports.execution.tracking.ReportExecutionTrackerBus;
import com.railcab.reports.generation.manual.dispatch.ManualReportDispatchService;
import com.railcab.reports.generation.manual.outcome.ManualExecutionOutcomeService;
import com.railcab.reports.generation.manual.preparation.ManualReportPreparationService;
import com.railcab.reports.generation.manual.queue.MerchantReportJobService;
import com.railcab.reports.generation.manual.queue.MerchantReportQueueResult;
import com.railcab.reports.generation.metadata.ReportsMetadataStateMachine;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.generation.metadata.model.ReportExecutionStep;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.execution.ReportAccessScopeService;
import com.railcab.reports.util.report.ReportChunkFileNameBuilder;
import com.railcab.reports.util.report.ReportFormatExecutionExpander;
import com.railcab.reports.util.report.ReportRowLimitResolver;
import com.railcab.reports.util.security.SecurityContextUtil;
import com.railcab.reports.util.report.UnifiedDataIterator;
import com.railcab.reports.validation.spec.ValidationFailure;
import com.railcab.reports.validation.spec.request.ReportSpecDateRangeSpecification;
import jakarta.mail.MessagingException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
public class ManualReportExecutionService implements com.railcab.reports.generation.manual.ManualReportExecutionUseCaseService {

    private static final ReportSpecDateRangeSpecification REPORT_SPEC_DATE_RANGE_SPEC =
            new ReportSpecDateRangeSpecification();

    private final ReportExecutionTrackerBus trackerBus;
    private final ObjectMapper mapper;
    private final ManualReportPreparationService manualReportPreparationService;
    private final ManualExecutionOutcomeService manualExecutionOutcomeService;
    private final ManualReportDispatchService manualReportDispatchService;
    private final ReportDomainEventPublisher domainEventPublisher;
    private final ReportExecutionCommandRunner commandRunner;
    private final ReportAccessScopeService reportAccessScopeService;
    private final MerchantReportJobService merchantReportJobService;

    public ManualReportExecutionService(ReportExecutionTrackerBus trackerBus,
                                        ObjectMapper mapper,
                                        ManualReportPreparationService manualReportPreparationService,
                                        ManualExecutionOutcomeService manualExecutionOutcomeService,
                                        ManualReportDispatchService manualReportDispatchService,
                                        ReportDomainEventPublisher domainEventPublisher,
                                        ReportExecutionCommandRunner commandRunner,
                                        ReportAccessScopeService reportAccessScopeService,
                                        MerchantReportJobService merchantReportJobService) {
        this.trackerBus = trackerBus;
        this.mapper = mapper;
        this.manualReportPreparationService = manualReportPreparationService;
        this.manualExecutionOutcomeService = manualExecutionOutcomeService;
        this.manualReportDispatchService = manualReportDispatchService;
        this.domainEventPublisher = domainEventPublisher;
        this.commandRunner = commandRunner;
        this.reportAccessScopeService = reportAccessScopeService;
        this.merchantReportJobService = merchantReportJobService;
    }

    public ResponseEntity<?> triggerReport(CommonRequestObject reqObj) {
        Instant executionStart = Instant.now();
        String username = SecurityContextUtil.currentUserIdOrThrow();
        ReportExecutionTracker tracker = trackerBus.createTracker(reqObj.getProductName(),
                ReportsConstants.TRACKER_REPORT_NAME_MANUAL_TRIGGER);
        ReportsMetadata metadata = initializeMetadata(reqObj.getProductName(), executionStart);
        try {
            ReportSpec request = mapper.convertValue(reqObj.getRequestObject(), ReportSpec.class);
            validateDateRanges(request);
            return handleMerchantSpecificReport(reqObj, request, tracker, metadata, executionStart, username);
        } catch (Exception e) {
            return manualExecutionOutcomeService.handleGlobalFailure(reqObj, tracker, metadata, executionStart, e);
        }
    }

    private void validateDateRanges(ReportSpec request) {
        java.util.Optional<ValidationFailure> failure = REPORT_SPEC_DATE_RANGE_SPEC.validate(request);
        if (failure.isPresent()) {
            throw new BadRequestException(failure.get().message(), failure.get().code());
        }
    }

    private ReportsMetadata initializeMetadata(String productName, Instant executionStart) {
        ReportsMetadata metadata = new ReportsMetadata();
        metadata.setProductName(productName);
        ReportsMetadataStateMachine.markInProgress(metadata);
        metadata.setAttemptCount(1);
        metadata.setExecutionStartTime(executionStart);
        return metadata;
    }

    private ResponseEntity<?> handleMerchantSpecificReport(CommonRequestObject reqObj, ReportSpec request,
                                                           ReportExecutionTracker tracker, ReportsMetadata metadata,
                                                           Instant executionStart, String username) throws MessagingException {
        String productName = reqObj.getProductName();
        String reportName = request.getOutputFileName();
        runCommand(1, "Validating request", () -> {
            manualReportPreparationService.validateRequest(reqObj, tracker);
            return null;
        });
        ReportSpec spec = runCommand(2, "Loading report specification for " + reportName,
                () -> manualReportPreparationService.loadReportSpec(productName, reportName, tracker));
        if (!reportAccessScopeService.canAccess(spec)) {
            throw new AccessDeniedException("User is not allowed to access this report");
        }
        ReportExecutionMode executionMode = resolveExecutionMode(request);
        if (!spec.supportsExecutionMode(executionMode)) {
            throw new BadRequestException("Report does not support " + executionMode + " execution",
                    ReportsConstants.USER_CODE_GENERATION_ERROR);
        }
		if (request.getFilters() != null && !request.getFilters().isEmpty()) {
			spec.setFilters(request.getFilters());
			// Filters being present IS the signal that they must be applied -- don't rely on a
			// separate flag the caller may omit, or they silently get dropped and the default
			// (unfiltered) report is generated instead.
			spec.setFiltersRequired(true);
		}
		applyExecutionDateRange(spec, request, executionMode);
		applyExecutionFrequency(spec, executionMode);
		if (request.getReportFormats() != null && !request.getReportFormats().isEmpty()) {
			spec.setReportFormats(request.getReportFormats());
			spec.setReportFormat(request.getReportFormats().get(0));
        }
        spec.setMerchantSpecific(request.isMerchantSpecific());
        if (spec.isMerchantSpecific()) {
            MerchantReportQueueResult queueResult;
            if (spec.getMerchantSelectionType() == EnumHelper.MerchantSelectionType.ALL) {
                queueResult = merchantReportJobService.enqueueAllMerchants(reqObj, spec, username);
            } else {
                List<String> merchantIds = (spec.getMerchantIds() != null && !spec.getMerchantIds().isEmpty())
                        ? spec.getMerchantIds()
                        : java.util.List.of();
                queueResult = merchantReportJobService.enqueueSelectedMerchants(reqObj, spec, merchantIds, username);
            }
            return merchantQueueResponse(productName, spec, queueResult);
        } else {
            return executeFormatPipelines(reqObj, spec, tracker, metadata, executionStart, username, null, null, null);
        }
    }

    private ResponseEntity<?> merchantQueueResponse(String productName, ReportSpec spec,
                                                    MerchantReportQueueResult queueResult) {
        Map<String, Object> response = Map.of(
                "productName", productName,
                "reportName", spec.getOutputFileName(),
                "batchId", queueResult.batchId(),
                "batchStatus", queueResult.status(),
                "totalMerchants", queueResult.totalMerchants(),
                "queuedMerchants", queueResult.queuedMerchants()
        );
        return ResponseEntity.accepted().body(CommonResponseObject.buildResponse(true,
                "Merchant report executions queued", response, 202, Instant.now()));
    }

    public void executeMerchantReportJob(CommonRequestObject reqObj, ReportSpec spec, String username,
                                         String merchantId, String batchId, Instant queuedAt, Instant startedAt,
                                         Integer attemptCount) {
        String productName = reqObj.getProductName();
        Instant merchantExecutionStart = startedAt != null ? startedAt : Instant.now();
        ReportExecutionTracker merchantTracker = trackerBus.createTracker(productName,
                ReportsConstants.TRACKER_REPORT_NAME_MANUAL_TRIGGER);
        ReportsMetadata merchantMetadata = initializeMetadata(productName, merchantExecutionStart);
        merchantMetadata.setQueuedAt(queuedAt);
        merchantMetadata.setAttemptCount(attemptCount);
        try {
            ReportSpec merchantSpec = mapper.convertValue(spec, ReportSpec.class);
            merchantSpec.setMerchantIds(java.util.List.of(merchantId));
            merchantSpec.setExecutionBatchId(batchId);
            executeFormatPipelines(reqObj, merchantSpec, merchantTracker, merchantMetadata, merchantExecutionStart,
                    username, merchantId, queuedAt, attemptCount);
        } catch (Exception ex) {
            log.error("Merchant report execution failed | product={} | report={} | merchantId={}",
                    productName, spec.getOutputFileName(), merchantId, ex);
            manualExecutionOutcomeService.handleGlobalFailure(reqObj, merchantTracker, merchantMetadata,
                    merchantExecutionStart, ex);
            if (ex instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw new RuntimeException(ex);
        }
    }

    private ResponseEntity<?> executeFormatPipelines(CommonRequestObject reqObj, ReportSpec spec,
                                                     ReportExecutionTracker tracker, ReportsMetadata metadata,
                                                     Instant executionStart, String username, String merchantId,
                                                     Instant queuedAt, Integer attemptCount)
            throws MessagingException {
        if (!ReportFormatExecutionExpander.hasMultipleFormats(spec)) {
            return executePipeline(reqObj, spec, tracker, metadata, executionStart, username, merchantId, queuedAt,
                    attemptCount);
        }
        List<Map<String, Object>> results = new ArrayList<>();
        for (EnumHelper.ReportFormatEnum format : ReportFormatExecutionExpander.resolveFormats(spec)) {
            ReportSpec formatSpec = ReportFormatExecutionExpander.cloneForFormat(mapper, spec, format);
            ResponseEntity<?> response = executePipeline(reqObj, formatSpec, tracker, metadata, executionStart,
                    username, merchantId, queuedAt, attemptCount);
            results.add(Map.of(
                    "format", format,
                    "status", response.getStatusCode().value(),
                    "response", response.getBody() != null ? response.getBody() : ""
            ));
        }
        return ResponseEntity.ok(CommonResponseObject.buildResponse(true,
                "Reports generated successfully for selected formats",
                Map.of("totalFormats", results.size(), "formats", results),
                200,
                Instant.now()));
    }

	private ReportExecutionMode resolveExecutionMode(ReportSpec request) {
		return request.hasCustomDateRange()
				? ReportExecutionMode.CUSTOM
				: ReportExecutionMode.MANUAL;
	}

	private void applyExecutionFrequency(ReportSpec spec, ReportExecutionMode executionMode) {
		boolean hasCustomFilters = Boolean.TRUE.equals(spec.isFiltersRequired())
				&& spec.getFilters() != null && !spec.getFilters().isEmpty();
		EnumHelper.ReportFrequencyEnum resolvedFrequency;
		if (hasCustomFilters && spec.getCustomFrequency() != null) {
			// A custom-filtered run always uses the report's customFrequency, regardless of
			// execution mode -- otherwise a plain MANUAL trigger (no custom date range) falls
			// back to manualFrequency and silently ignores the frequency intended for filtered runs.
			resolvedFrequency = spec.getCustomFrequency();
		} else {
			resolvedFrequency = switch (executionMode) {
				case CUSTOM, ETL -> spec.getCustomFrequency() != null ? spec.getCustomFrequency() : spec.getReportFrequency();
				case MANUAL -> spec.getManualFrequency() != null ? spec.getManualFrequency() : spec.getReportFrequency();
				case SCHEDULER -> spec.getSchedulerFrequency() != null ? spec.getSchedulerFrequency() : spec.getReportFrequency();
			};
		}
		if (resolvedFrequency != null) {
			spec.setReportFrequency(resolvedFrequency);
		}
	}

	private void applyExecutionDateRange(ReportSpec spec, ReportSpec request, ReportExecutionMode executionMode) {
		spec.clearExecutionDateRanges();
		spec.setSchedules(null);
		if (executionMode == ReportExecutionMode.CUSTOM && request.hasCustomDateRange()) {
			spec.setCustomFromDate(request.getCustomFromDate());
			spec.setCustomToDate(request.getCustomToDate());
		} else if (executionMode == ReportExecutionMode.MANUAL && request.hasManualDateRange()) {
			spec.setManualFromDate(request.getManualFromDate());
			spec.setManualToDate(request.getManualToDate());
		}
	}

	private ResponseEntity<?> executePipeline(CommonRequestObject reqObj, ReportSpec spec, ReportExecutionTracker tracker,
                                              ReportsMetadata metadata, Instant executionStart, String username,
                                              String merchantId, Instant queuedAt, Integer attemptCount)
            throws MessagingException {
        long pipelineStart = System.currentTimeMillis();
        String productName = reqObj.getProductName();
        String reportName = spec.getOutputFileName();
        log.info("===== REPORT EXECUTION PIPELINE STARTED =====");
        log.info("Product: {}, Report: {}, User: {}, StartTime: {}", productName, reportName, username, executionStart);
        try {
            ReportsMetadata initialMetadata = metadata;
            SystemConfiguration systemConfig = runCommand(3,
                    "Loading system configuration for product " + productName,
                    () -> manualReportPreparationService.loadSystemConfig(productName, spec, tracker, initialMetadata, executionStart));

            CommonResponseObject rowCountResponse = runCommand(4, "Retrieving row count (if required)",
                    () -> manualReportPreparationService.retrieveRowCountIfRequired(spec, systemConfig, merchantId));
            log.info("Row count retrieval response: {}", rowCountResponse.getResponseObject());

            long totalRows = extractFoundCount(rowCountResponse);
            FormatFallbackDecision fallbackDecision = runCommand(5, "Evaluating CSV fallback (if required)",
                    () -> applyCsvFallbackIfLimitExceeded(spec, systemConfig, rowCountResponse, tracker));

            long xlsxRowsPerFileLimit = ReportRowLimitResolver.resolveXlsxFileRowLimit(spec, systemConfig);
            EnumHelper.XlsxOverflowMode xlsxOverflowMode =
                    ReportRowLimitResolver.resolveXlsxOverflowMode(spec, systemConfig);
            if (shouldGenerateChunkedXlsx(spec, totalRows, xlsxRowsPerFileLimit, xlsxOverflowMode)) {
                return executeChunkedXlsxPipeline(spec, tracker, initialMetadata, executionStart, username, merchantId,
                        productName, totalRows, systemConfig, pipelineStart, xlsxRowsPerFileLimit, queuedAt, attemptCount);
            }

            if (shouldValidateRowCount(spec, totalRows, xlsxRowsPerFileLimit, xlsxOverflowMode)) {
                runCommand(6, "Validating row count (if required)", () -> {
                    manualReportPreparationService.validateRowCountIfRequired(spec, systemConfig, merchantId);
                    return null;
                });
            }

            UnifiedDataIterator dataSource = runCommand(7, "Fetching report data from data source",
                    () -> manualReportPreparationService.fetchReportData(spec, systemConfig, tracker, initialMetadata, merchantId, executionStart));

            log.info("Step 8: Building report file name");
            String fileName = manualReportDispatchService.buildReportFileName(spec, productName);
            log.info("Generated file name: {}", fileName);

            metadata = runCommand(9, "Creating metadata entry",
                    () -> createMetadata(spec, productName, fileName, username, tracker, merchantId, executionStart,
                            queuedAt, attemptCount));
            applyFallbackContext(metadata, fallbackDecision);
            log.info("Metadata created with ID: {}", metadata.getId());
            ReportsMetadata executionMetadata = metadata;

            var executionResult = runCommand(10, "Generating report file",
                    () -> manualReportDispatchService.generateReportFile(dataSource, systemConfig, spec, fileName, executionMetadata, productName));
            executionMetadata.setTotalRecordsProcessed(executionResult.getTotalRecords());
            log.info("File generated at path: {}", executionResult.getFilePath());
            ReportsMetadataStateMachine.markGenerated(executionMetadata);

            DeliveryResult deliveryResult = runCommand(11, "Dispatching report (Email/S3/SFTP/etc)",
                    () -> manualReportDispatchService.dispatchReport(productName, fileName, executionResult.getFilePath(), spec, systemConfig, tracker));
            executionMetadata.setFilePath(deliveryResult.getFilePath());
            domainEventPublisher.publishUserNotification(null, "Report Generated Successfully",
                    "Your report '" + fileName + "' has been generated successfully.", ReportsConstants.NOTIFICATION_CATEGORY_REPORTS, ReportsConstants.STATUS_SUCCESS);

            runCommand(12, "Finalizing execution and updating metadata", () -> {
                executionMetadata.setDeliveryChannel("NMS");
                executionMetadata.setDeliveryStatus(deliveryResult.getDeliveryStatus());
                executionMetadata.setFileSizeBytes(deliveryResult.getFileSize());
                ReportsMetadataStateMachine.markGenerated(executionMetadata);
                manualExecutionOutcomeService.finalizeExecution(executionMetadata, tracker, executionStart, executionResult);
                return null;
            });
            log.info("===== REPORT EXECUTION COMPLETED SUCCESSFULLY =====");
            log.info("Total Pipeline Time: {} ms", System.currentTimeMillis() - pipelineStart);
            return manualReportDispatchService.streamResponse(deliveryResult, fileName, systemConfig);
        } catch (Exception ex) {
            log.error("===== REPORT EXECUTION FAILED =====");
            log.error("Product: {}, Report: {}, User: {}", productName, reportName, username);
            log.error("Error Message: {}", ex.getMessage(), ex);
            throw ex;
        }
    }

    private ResponseEntity<?> executeChunkedXlsxPipeline(ReportSpec spec, ReportExecutionTracker tracker,
                                                         ReportsMetadata initialMetadata, Instant executionStart,
                                                         String username, String merchantId, String productName,
                                                         long totalRows, SystemConfiguration systemConfig,
                                                         long pipelineStart, long xlsxChunkRowLimit, Instant queuedAt,
                                                         Integer attemptCount) throws MessagingException {
        int totalChunks = (int) Math.ceil((double) totalRows / xlsxChunkRowLimit);
        log.info("XLSX chunked generation started | report={} | totalRows={} | chunkSize={} | totalChunks={}",
                spec.getOutputFileName(), totalRows, xlsxChunkRowLimit, totalChunks);

        UnifiedDataIterator dataSource = runCommand(5, "Fetching report data from data source",
                () -> manualReportPreparationService.fetchReportData(spec, systemConfig, tracker, initialMetadata,
                        merchantId, executionStart));
        boolean dataSourceClosed = false;
        List<Map<String, Object>> generatedFiles = new ArrayList<>();
        String baseFileName = manualReportDispatchService.buildReportFileName(spec, productName);

        try {
            for (int chunkIndex = 1; chunkIndex <= totalChunks; chunkIndex++) {
                long startRow = ((long) (chunkIndex - 1) * xlsxChunkRowLimit) + 1;
                long endRow = Math.min((long) chunkIndex * xlsxChunkRowLimit, totalRows);
                String chunkFileName = ReportChunkFileNameBuilder.buildStorageChunkFileName(baseFileName, chunkIndex,
                        totalChunks, startRow, endRow);
                boolean closeAfterChunk = chunkIndex == totalChunks;

                ReportsMetadata chunkMetadata = runCommand(6, "Creating metadata entry for chunk " + chunkIndex + " of " + totalChunks,
                        () -> createMetadata(spec, productName, chunkFileName, username, tracker, merchantId,
                                executionStart, queuedAt, attemptCount));
                log.info("Chunk metadata created with ID: {}", chunkMetadata.getId());

                var executionResult = runCommand(7, "Generating report file chunk " + chunkIndex + " of " + totalChunks,
                        () -> manualReportDispatchService.generateReportFileChunk(dataSource, systemConfig, spec,
                                chunkFileName, chunkMetadata, productName, xlsxChunkRowLimit, closeAfterChunk));
                dataSourceClosed = closeAfterChunk;
                chunkMetadata.setTotalRecordsProcessed(executionResult.getTotalRecords());
                String metadataFileName = ReportChunkFileNameBuilder.buildMetadataChunkFileName(baseFileName,
                        chunkIndex, totalChunks, executionResult.getChunkDataStartDate(),
                        executionResult.getChunkDataEndDate(), chunkFileName);
                chunkMetadata.setFileName(metadataFileName);
                log.info("Chunk file generated | s3FileName={} | metadataFileName={} | path={} | records={} | dataDateRange={} to {}",
                        chunkFileName, metadataFileName, executionResult.getFilePath(), executionResult.getTotalRecords(),
                        executionResult.getChunkDataStartDate(), executionResult.getChunkDataEndDate());
                ReportsMetadataStateMachine.markGenerated(chunkMetadata);

                DeliveryResult deliveryResult = runCommand(8, "Dispatching report chunk " + chunkIndex + " of " + totalChunks,
                        () -> manualReportDispatchService.dispatchReport(productName, chunkFileName,
                                executionResult.getFilePath(), spec, systemConfig, tracker));
                chunkMetadata.setFilePath(deliveryResult.getFilePath());
                domainEventPublisher.publishUserNotification(null, "Report Generated Successfully",
                        "Your report '" + chunkFileName + "' has been generated successfully.", ReportsConstants.NOTIFICATION_CATEGORY_REPORTS, ReportsConstants.STATUS_SUCCESS);

                ReportsMetadata finalChunkMetadata = chunkMetadata;
                runCommand(9, "Finalizing report chunk " + chunkIndex + " of " + totalChunks, () -> {
                    finalChunkMetadata.setDeliveryChannel("NMS");
                    finalChunkMetadata.setDeliveryStatus(deliveryResult.getDeliveryStatus());
                    finalChunkMetadata.setFileSizeBytes(deliveryResult.getFileSize());
                    ReportsMetadataStateMachine.markGenerated(finalChunkMetadata);
                    manualExecutionOutcomeService.finalizeExecution(finalChunkMetadata, tracker, executionStart, executionResult);
                    return null;
                });

                generatedFiles.add(Map.of(
                        "s3FileName", chunkFileName,
                        "metadataFileName", metadataFileName,
                        "filePath", deliveryResult.getFilePath(),
                        "startRow", startRow,
                        "endRow", endRow,
                        "records", executionResult.getTotalRecords()
                ));
            }
        } finally {
            if (!dataSourceClosed) {
                dataSource.close();
            }
        }

        log.info("===== CHUNKED XLSX REPORT EXECUTION COMPLETED SUCCESSFULLY =====");
        log.info("Total Pipeline Time: {} ms", System.currentTimeMillis() - pipelineStart);
        return ResponseEntity.ok(CommonResponseObject.buildResponse(true,
                "Reports generated successfully",
                Map.of("totalRecords", totalRows, "totalFiles", totalChunks, "files", generatedFiles),
                200,
                Instant.now()));
    }

    private boolean shouldGenerateChunkedXlsx(ReportSpec spec, long totalRows, long xlsxRowsPerFileLimit,
                                              EnumHelper.XlsxOverflowMode xlsxOverflowMode) {
        return spec.getReportFormat() == EnumHelper.ReportFormatEnum.XLSX
                && xlsxOverflowMode == EnumHelper.XlsxOverflowMode.MULTIPLE_FILES
                && totalRows > xlsxRowsPerFileLimit;
    }

    private boolean shouldValidateRowCount(ReportSpec spec, long totalRows, long xlsxRowsPerFileLimit,
                                           EnumHelper.XlsxOverflowMode xlsxOverflowMode) {
        if (spec.getReportFormat() != EnumHelper.ReportFormatEnum.XLSX) {
            return true;
        }
        return xlsxOverflowMode == EnumHelper.XlsxOverflowMode.CSV_FALLBACK || totalRows <= xlsxRowsPerFileLimit;
    }

    private ReportsMetadata createMetadata(ReportSpec spec, String productName, String fileName, String username,
                                           ReportExecutionTracker tracker, String merchantId, Instant executionStart,
                                           Instant queuedAt, Integer attemptCount) {
        if (queuedAt == null && attemptCount == null) {
            return manualExecutionOutcomeService.createMetadata(spec, productName, fileName, username, tracker,
                    merchantId);
        }
        return manualExecutionOutcomeService.createMetadata(spec, productName, fileName, username, tracker, merchantId,
                executionStart, queuedAt, attemptCount);
    }

    private FormatFallbackDecision applyCsvFallbackIfLimitExceeded(ReportSpec spec, SystemConfiguration systemConfig,
                                                                   CommonResponseObject rowCountResponse,
                                                                   ReportExecutionTracker tracker) {
        EnumHelper.ReportFormatEnum requestedFormat = spec.getReportFormat();
        if (requestedFormat != EnumHelper.ReportFormatEnum.XLSX && requestedFormat != EnumHelper.ReportFormatEnum.PDF) {
            return FormatFallbackDecision.notApplied(requestedFormat);
        }
        if (requestedFormat == EnumHelper.ReportFormatEnum.XLSX
                && ReportRowLimitResolver.resolveXlsxOverflowMode(spec, systemConfig)
                != EnumHelper.XlsxOverflowMode.CSV_FALLBACK) {
            return FormatFallbackDecision.notApplied(requestedFormat);
        }
        long found = extractFoundCount(rowCountResponse);
        Long allowed = extractAllowedCount(rowCountResponse);
        if (allowed == null || found <= allowed) {
            return FormatFallbackDecision.notApplied(requestedFormat);
        }

        String reason = "Requested " + requestedFormat + " was switched to CSV because row count " + found
                + " exceeded configured " + requestedFormat + " limit " + allowed;
        ReportExecutionStep step = tracker.start(EnumHelper.ReportExecutionStage.REPORT_FORMAT_FALLBACK,
                ReportsConstants.EXECUTION_TYPE_MANUAL);
        spec.setReportFormat(EnumHelper.ReportFormatEnum.CSV);
        tracker.complete(step, reason);
        log.warn("Report format fallback applied | report={} | requestedFormat={} | actualFormat=CSV | found={} | allowed={}",
                spec.getOutputFileName(), requestedFormat, found, allowed);
        return new FormatFallbackDecision(true, requestedFormat, EnumHelper.ReportFormatEnum.CSV, reason, found, allowed);
    }

    private Long extractAllowedCount(CommonResponseObject response) {
        if (response != null && response.getResponseObject() instanceof Map<?, ?> map) {
            Object allowed = map.get("allowed");
            if (allowed instanceof Number number) {
                return number.longValue();
            }
        }
        return null;
    }

    private void applyFallbackContext(ReportsMetadata metadata, FormatFallbackDecision fallbackDecision) {
        if (metadata == null || fallbackDecision == null || !fallbackDecision.applied()) {
            return;
        }
        Map<String, Object> context = metadata.getExecutionContext() == null
                ? new HashMap<>()
                : new HashMap<>(metadata.getExecutionContext());
        context.put("formatFallbackApplied", true);
        context.put("requestedReportFormat", fallbackDecision.requestedFormat().name());
        context.put("actualReportFormat", fallbackDecision.actualFormat().name());
        context.put("formatFallbackReason", fallbackDecision.reason());
        context.put("formatFallbackFoundRows", fallbackDecision.foundRows());
        context.put("formatFallbackAllowedRows", fallbackDecision.allowedRows());
        metadata.setExecutionContext(context);
    }

    private long extractFoundCount(CommonResponseObject response) {
        if (response != null && response.getResponseObject() instanceof Map<?, ?> map) {
            Object found = map.get("found");
            if (found instanceof Number number) {
                return number.longValue();
            }
        }
        return 0L;
    }

    private <T> T runCommand(int stepNumber, String description, CommandSupplier<T> supplier) throws MessagingException {
        try {
            return commandRunner.run(new ReportExecutionCommand<>() {
                @Override
                public int stepNumber() {
                    return stepNumber;
                }

                @Override
                public String description() {
                    return description;
                }

                @Override
                public T execute() throws Exception {
                    return supplier.get();
                }
            });
        } catch (MessagingException e) {
            throw e;
        } catch (Exception e) {
            if (e instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw new RuntimeException(e);
        }
    }

    @FunctionalInterface
    private interface CommandSupplier<T> {
        T get() throws Exception;
    }

    private record FormatFallbackDecision(boolean applied, EnumHelper.ReportFormatEnum requestedFormat,
                                          EnumHelper.ReportFormatEnum actualFormat, String reason,
                                          long foundRows, Long allowedRows) {
        private static FormatFallbackDecision notApplied(EnumHelper.ReportFormatEnum requestedFormat) {
            return new FormatFallbackDecision(false, requestedFormat, requestedFormat, null, 0L, null);
        }
    }
}
