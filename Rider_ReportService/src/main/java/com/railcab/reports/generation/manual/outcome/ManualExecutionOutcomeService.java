package com.railcab.reports.generation.manual.outcome;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.constants.EnumHelper;
import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.generation.metadata.repository.ReportsMetadataRepository;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.generation.dto.ReportExecutionResult;
import com.railcab.reports.domain.events.ReportDomainEventPublisher;
import com.railcab.reports.exceptions.BadRequestException;
import com.railcab.reports.generation.exception.ConfigMissingException;
import com.railcab.reports.datasources.exception.DataSourceException;
import com.railcab.reports.generation.exception.NoDataFoundException;
import com.railcab.reports.generation.exception.ReportsExecutionException;
import com.railcab.reports.execution.tracking.ReportExecutionTracker;
import com.railcab.reports.execution.tracking.ReportExecutionTrackerBus;
import com.railcab.reports.generation.metadata.ReportsMetadataStateMachine;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.generation.metadata.model.ReportExecutionStep;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.generation.config.ReportConfigService;
import com.railcab.reports.generation.delivery.ReportDeliveryService;
import com.railcab.reports.generation.metadata.ReportMetadataService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;

@Service
@Slf4j
public class ManualExecutionOutcomeService {

    private final ReportMetadataService reportMetadataService;
    private final ReportsMetadataRepository reportsMetadataRepository;
    private final ReportExecutionTrackerBus trackerBus;
    private final ObjectMapper mapper;
    private final ReportConfigService configService;
    private final ReportDeliveryService deliveryService;
    private final ReportDomainEventPublisher domainEventPublisher;

    public ManualExecutionOutcomeService(ReportMetadataService reportMetadataService,
                                         ReportsMetadataRepository reportsMetadataRepository,
                                         ReportExecutionTrackerBus trackerBus,
                                         ObjectMapper mapper,
                                         ReportConfigService configService,
                                         ReportDeliveryService deliveryService,
                                         ReportDomainEventPublisher domainEventPublisher) {
        this.reportMetadataService = reportMetadataService;
        this.reportsMetadataRepository = reportsMetadataRepository;
        this.trackerBus = trackerBus;
        this.mapper = mapper;
        this.configService = configService;
        this.deliveryService = deliveryService;
        this.domainEventPublisher = domainEventPublisher;
    }

    public ReportsMetadata createMetadata(ReportSpec spec, String productName, String fileName, String username,
                                          ReportExecutionTracker tracker, String merchantId) {
        return createMetadata(spec, productName, fileName, username, tracker, merchantId, null, null, null);
    }

    public ReportsMetadata createMetadata(ReportSpec spec, String productName, String fileName, String username,
                                          ReportExecutionTracker tracker, String merchantId, Instant executionStart,
                                          Instant queuedAt, Integer attemptCount) {
        ReportExecutionStep step = tracker.start(EnumHelper.ReportExecutionStage.CREATE_METADATA,
                ReportsConstants.EXECUTION_TYPE_MANUAL);
        ReportsMetadata metadata = reportMetadataService.createMetadataRecord(spec, productName, fileName, username, merchantId);
        ReportsMetadataStateMachine.markInProgress(metadata);
        applyQueueLifecycle(metadata, spec, tracker, executionStart, queuedAt, attemptCount);
        tracker.complete(step, ReportsConstants.METADATA_CREATED_MSG);
        metadata.setExecutionSteps(tracker.getSteps());
        reportsMetadataRepository.update(metadata);
        return metadata;
    }

    private void applyQueueLifecycle(ReportsMetadata metadata, ReportSpec spec, ReportExecutionTracker tracker,
                                     Instant executionStart, Instant queuedAt, Integer attemptCount) {
        if (executionStart != null) {
            metadata.setExecutionStartTime(executionStart);
        }
        if (queuedAt != null) {
            metadata.setQueuedAt(queuedAt);
        }
        if (attemptCount != null) {
            metadata.setAttemptCount(attemptCount);
        }
        if (spec.getExecutionBatchId() != null && !spec.getExecutionBatchId().isBlank()) {
            metadata.setParentRequestId(spec.getExecutionBatchId());
        }
        metadata.setCorrelationId(tracker.getCorrelationId());
    }

    public void finalizeExecution(ReportsMetadata metadata, ReportExecutionTracker tracker, Instant executionStart,
                                  ReportExecutionResult executionResult) {
        ReportExecutionStep step = tracker.start(EnumHelper.ReportExecutionStage.UPDATE_EXECUTION_STATS,
                ReportsConstants.EXECUTION_TYPE_MANUAL);
        reportMetadataService.markExecutionSuccess(executionResult.getSpec());
        reportMetadataService.saveUpdatedSpecToConfiguration(executionResult.getSpec(), metadata.getProductName());
        tracker.complete(step, ReportsConstants.EXEC_STATS_UPDATED_MSG);
        step = tracker.start(EnumHelper.ReportExecutionStage.METADATA_PERSISTED,
                ReportsConstants.EXECUTION_TYPE_MANUAL);
        tracker.complete(step, ReportsConstants.TRACKER_METADATA_PERSISTED);
        tracker.markCompleted();
        reportMetadataService.persistExecution(metadata, tracker, executionStart);
        log.info(ReportsConstants.LOG_FINAL_METADATA, metadata);
    }

    public ResponseEntity<?> handleGlobalFailure(CommonRequestObject reqObj, ReportExecutionTracker tracker,
                                                 ReportsMetadata metadata, Instant executionStart, Exception e) {
        ReportExecutionStep failed = tracker.start(EnumHelper.ReportExecutionStage.EXECUTION_FAILED,
                ReportsConstants.EXECUTION_TYPE_MANUAL);
        String userMsg = resolveUserMessage(e, ReportsConstants.USER_MSG_GENERATION_ERROR);
        String userCode = resolveUserCode(e, ReportsConstants.USER_CODE_GENERATION_ERROR);
        tracker.fail(failed, userMsg, false);
        markFailedMetadata(metadata, userMsg, userCode);
        trackerBus.markFailed(tracker.getProductName(), tracker.getReportName(), tracker.getCorrelationId(), userMsg);
        trackerBus.removeTracker(tracker.getProductName(), tracker.getReportName(), tracker.getCorrelationId());
        reportMetadataService.persistExecution(metadata, tracker, executionStart);
        ReportSpec request = mapper.convertValue(reqObj.getRequestObject(), ReportSpec.class);
        try {
            SystemConfiguration systemConfig = configService.fetchSystemConfig(reqObj.getProductName());
            ReportSpec spec = configService.loadSpecFromConfiguration(systemConfig.getProductName(), request.getOutputFileName());
            deliveryService.sendFailureNotification(reqObj.getProductName(), null, userCode, userMsg, spec, systemConfig);
        } catch (Exception ignored) {
            log.warn("Failure notification sending failed", ignored);
        }
        domainEventPublisher.publishUserNotification(null, "Report Trigger Failed", userMsg, ReportsConstants.NOTIFICATION_CATEGORY_REPORTS, ReportsConstants.STATUS_FAILED);

        log.error(ReportsConstants.MANUAL_TRIGGER_FAILED_MSG, e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(CommonResponseObject.buildResponse(false,
                userMsg, Map.of(ReportsConstants.KEY_FAILURE_CODE, userCode), 500, Instant.now()));
    }

    private void markFailedMetadata(ReportsMetadata metadata, String userMsg, String userCode) {
        ReportsMetadataStateMachine.markFailed(metadata, EnumHelper.FileStatusEnum.FAILED, userMsg, userCode);
    }

    private String resolveUserCode(Exception e, String defaultCode) {
        Throwable known = resolveKnownException(e);
        if (known instanceof ReportsExecutionException rex) {
            return rex.getCode();
        }
        if (known instanceof DataSourceException dex) {
            return dex.getCode();
        }
        if (known instanceof BadRequestException brx) {
            return brx.getCode();
        }
        if (known instanceof ConfigMissingException cmx) {
            return cmx.getCode();
        }
        if (known instanceof NoDataFoundException ndx && ndx.getCode() != null && !ndx.getCode().isBlank()) {
            return ndx.getCode();
        }
        return defaultCode;
    }

    private String resolveUserMessage(Exception e, String defaultMsg) {
        Throwable known = resolveKnownException(e);
        if (known != null && known.getMessage() != null && !known.getMessage().isBlank()) {
            return known.getMessage();
        }
        return defaultMsg;
    }

    private Throwable resolveKnownException(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof ReportsExecutionException
                    || current instanceof DataSourceException
                    || current instanceof BadRequestException
                    || current instanceof ConfigMissingException
                    || current instanceof NoDataFoundException) {
                return current;
            }
            current = current.getCause();
        }
        return null;
    }
}
