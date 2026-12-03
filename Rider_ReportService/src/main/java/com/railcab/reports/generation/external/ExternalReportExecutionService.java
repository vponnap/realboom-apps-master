package com.railcab.reports.generation.external;

import com.railcab.reports.constants.EnumHelper;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.domain.events.ReportDomainEventPublisher;
import com.railcab.reports.execution.command.ReportExecutionCommand;
import com.railcab.reports.execution.command.ReportExecutionCommandRunner;
import com.railcab.reports.execution.tracking.ReportExecutionTracker;
import com.railcab.reports.execution.tracking.ReportExecutionTrackerBus;
import com.railcab.reports.generation.delivery.dto.DeliveryResult;
import com.railcab.reports.generation.manual.dispatch.ManualReportDispatchService;
import com.railcab.reports.generation.manual.outcome.ManualExecutionOutcomeService;
import com.railcab.reports.generation.manual.preparation.ManualReportPreparationService;
import com.railcab.reports.generation.metadata.ReportsMetadataStateMachine;
import com.railcab.reports.generation.metadata.model.ReportExecutionStep;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.util.report.ReportRowLimitResolver;
import com.railcab.reports.util.report.UnifiedDataIterator;
import com.railcab.reports.util.security.SecurityContextUtil;
import jakarta.mail.MessagingException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
@RequiredArgsConstructor
public class ExternalReportExecutionService {

    private final ReportExecutionTrackerBus trackerBus;
    private final ManualReportPreparationService manualReportPreparationService;
    private final ManualExecutionOutcomeService manualExecutionOutcomeService;
    private final ManualReportDispatchService manualReportDispatchService;
    private final ReportDomainEventPublisher domainEventPublisher;
    private final ReportExecutionCommandRunner commandRunner;

    public ResponseEntity<?> triggerReport(ReportSpec spec, String productName, String merchantId) {
        Instant executionStart = Instant.now();
        String username = SecurityContextUtil.currentUserIdOrThrow();
        ReportExecutionTracker tracker = trackerBus.createTracker(productName,
                ReportsConstants.TRACKER_REPORT_NAME_MANUAL_TRIGGER);
        ReportsMetadata metadata = new ReportsMetadata();
        metadata.setProductName(productName);
        ReportsMetadataStateMachine.markInProgress(metadata);
        metadata.setAttemptCount(1);
        metadata.setExecutionEndTime(executionStart);

        try {
            return executePipeline(spec, tracker, metadata, executionStart, username, merchantId, productName);
        } catch (Exception e) {
            CommonRequestObject reqObj = CommonRequestObject.buildRequest(false, null, spec);
            reqObj.setProductName(productName);
            return manualExecutionOutcomeService.handleGlobalFailure(reqObj, tracker, metadata, executionStart, e);
        }
    }

    private ResponseEntity<?> executePipeline(ReportSpec spec, ReportExecutionTracker tracker,
                                               ReportsMetadata metadata, Instant executionStart,
                                               String username, String merchantId, String productName) throws MessagingException {
        long pipelineStart = System.currentTimeMillis();
        String reportName = spec.getOutputFileName();
        log.info("===== [EXTERNAL] REPORT EXECUTION PIPELINE STARTED =====");
        log.info("Product={} Report={} User={}", productName, reportName, username);
        try {
            ReportsMetadata initialMetadata = metadata;

            SystemConfiguration systemConfig = runCommand(1, "Loading system configuration",
                    () -> manualReportPreparationService.loadSystemConfig(productName, spec, tracker, initialMetadata, executionStart));

            CommonResponseObject rowCountResponse = runCommand(2, "Retrieving row count",
                    () -> manualReportPreparationService.retrieveRowCountIfRequired(spec, systemConfig, merchantId));

            long totalRows = extractFoundCount(rowCountResponse);
            FormatFallbackDecision fallbackDecision = runCommand(3, "Evaluating format fallback",
                    () -> applyCsvFallbackIfLimitExceeded(spec, rowCountResponse, tracker));

            runCommand(4, "Validating row count", () -> {
                manualReportPreparationService.validateRowCountIfRequired(spec, systemConfig, merchantId);
                return null;
            });

            UnifiedDataIterator dataSource = runCommand(5, "Fetching report data",
                    () -> manualReportPreparationService.fetchReportData(spec, systemConfig, tracker, initialMetadata, merchantId, executionStart));

            String fileName = manualReportDispatchService.buildReportFileName(spec, productName);
            log.info("[EXTERNAL] Generated file name: {}", fileName);

            metadata = runCommand(6, "Creating metadata entry",
                    () -> manualExecutionOutcomeService.createMetadata(spec, productName, fileName, username, tracker, merchantId));
            applyFallbackContext(metadata, fallbackDecision);
            ReportsMetadata executionMetadata = metadata;

            var executionResult = runCommand(7, "Generating report file",
                    () -> manualReportDispatchService.generateReportFile(dataSource, systemConfig, spec, fileName, executionMetadata, productName));
            executionMetadata.setTotalRecordsProcessed(executionResult.getTotalRecords());
            ReportsMetadataStateMachine.markGenerated(executionMetadata);

            long actualRecords = executionResult.getTotalRecords();
            boolean isLargeReport = actualRecords > ReportsConstants.LARGE_REPORT_ROW_THRESHOLD;
            log.info("[EXTERNAL] Delivery decision | records={} | threshold={} | isLargeReport={}",
                    actualRecords, ReportsConstants.LARGE_REPORT_ROW_THRESHOLD, isLargeReport);

            DeliveryResult deliveryResult = runCommand(8, "Dispatching report",
                    () -> manualReportDispatchService.dispatchReport(productName, fileName, executionResult.getFilePath(), spec, systemConfig, tracker));
            executionMetadata.setFilePath(deliveryResult.getFilePath());
            domainEventPublisher.publishUserNotification(null, "Report Generated Successfully",
                    "Your report '" + fileName + "' has been generated successfully.", ReportsConstants.NOTIFICATION_CATEGORY_REPORTS, ReportsConstants.STATUS_SUCCESS);

            runCommand(9, "Finalizing metadata", () -> {
                executionMetadata.setDeliveryChannel("NMS");
                executionMetadata.setDeliveryStatus(deliveryResult.getDeliveryStatus());
                executionMetadata.setFileSizeBytes(deliveryResult.getFileSize());
                ReportsMetadataStateMachine.markGenerated(executionMetadata);
                manualExecutionOutcomeService.finalizeExecution(executionMetadata, tracker, executionStart, executionResult);
                return null;
            });

            log.info("===== [EXTERNAL] REPORT EXECUTION COMPLETED | pipeline={}ms =====",
                    System.currentTimeMillis() - pipelineStart);

            if (isLargeReport) {
                return ResponseEntity.ok(CommonResponseObject.buildResponse(true,
                        "Report contains " + actualRecords + " records and has been sent to merchant email",
                        Map.of("totalRecords", actualRecords, "emailSent", true,
                                "recipients", spec.getEmailRecipients() != null ? spec.getEmailRecipients() : List.of()),
                        200, Instant.now()));
            }
            return manualReportDispatchService.streamResponse(deliveryResult, fileName, systemConfig);

        } catch (Exception ex) {
            log.error("===== [EXTERNAL] REPORT EXECUTION FAILED | product={} report={} user={} =====",
                    productName, reportName, username);
            log.error("Error: {}", ex.getMessage(), ex);
            throw ex;
        }
    }

    private long extractFoundCount(CommonResponseObject response) {
        if (response != null && response.getResponseObject() instanceof Map<?, ?> map) {
            Object found = map.get("found");
            if (found instanceof Number number) return number.longValue();
        }
        return 0L;
    }

    private Long extractAllowedCount(CommonResponseObject response) {
        if (response != null && response.getResponseObject() instanceof Map<?, ?> map) {
            Object allowed = map.get("allowed");
            if (allowed instanceof Number number) return number.longValue();
        }
        return null;
    }

    private FormatFallbackDecision applyCsvFallbackIfLimitExceeded(ReportSpec spec, CommonResponseObject rowCountResponse,
                                                                    ReportExecutionTracker tracker) {
        EnumHelper.ReportFormatEnum requestedFormat = spec.getReportFormat();
        if (requestedFormat != EnumHelper.ReportFormatEnum.XLSX && requestedFormat != EnumHelper.ReportFormatEnum.PDF) {
            return FormatFallbackDecision.notApplied(requestedFormat);
        }
        long found = extractFoundCount(rowCountResponse);
        Long allowed = extractAllowedCount(rowCountResponse);
        if (allowed == null || found <= allowed) {
            return FormatFallbackDecision.notApplied(requestedFormat);
        }
        String reason = "Requested " + requestedFormat + " switched to CSV: row count " + found
                + " exceeded limit " + allowed;
        ReportExecutionStep step = tracker.start(EnumHelper.ReportExecutionStage.REPORT_FORMAT_FALLBACK,
                ReportsConstants.EXECUTION_TYPE_MANUAL);
        spec.setReportFormat(EnumHelper.ReportFormatEnum.CSV);
        tracker.complete(step, reason);
        log.warn("[EXTERNAL] Format fallback | {}→CSV | found={} allowed={}", requestedFormat, found, allowed);
        return new FormatFallbackDecision(true, requestedFormat, EnumHelper.ReportFormatEnum.CSV, reason, found, allowed);
    }

    private void applyFallbackContext(ReportsMetadata metadata, FormatFallbackDecision fallbackDecision) {
        if (metadata == null || fallbackDecision == null || !fallbackDecision.applied()) return;
        Map<String, Object> context = metadata.getExecutionContext() == null
                ? new HashMap<>() : new HashMap<>(metadata.getExecutionContext());
        context.put("formatFallbackApplied", true);
        context.put("requestedReportFormat", fallbackDecision.requestedFormat().name());
        context.put("actualReportFormat", fallbackDecision.actualFormat().name());
        context.put("formatFallbackReason", fallbackDecision.reason());
        context.put("formatFallbackFoundRows", fallbackDecision.foundRows());
        context.put("formatFallbackAllowedRows", fallbackDecision.allowedRows());
        metadata.setExecutionContext(context);
    }

    private <T> T runCommand(int stepNumber, String description, CommandSupplier<T> supplier) throws MessagingException {
        try {
            return commandRunner.run(new ReportExecutionCommand<>() {
                @Override public int stepNumber() { return stepNumber; }
                @Override public String description() { return description; }
                @Override public T execute() throws Exception { return supplier.get(); }
            });
        } catch (MessagingException e) {
            throw e;
        } catch (Exception e) {
            throw (e instanceof RuntimeException re) ? re : new RuntimeException(e);
        }
    }

    @FunctionalInterface
    private interface CommandSupplier<T> {
        T get() throws Exception;
    }

    private record FormatFallbackDecision(boolean applied, EnumHelper.ReportFormatEnum requestedFormat,
                                          EnumHelper.ReportFormatEnum actualFormat, String reason,
                                          long foundRows, Long allowedRows) {
        static FormatFallbackDecision notApplied(EnumHelper.ReportFormatEnum fmt) {
            return new FormatFallbackDecision(false, fmt, fmt, null, 0L, null);
        }
    }
}
