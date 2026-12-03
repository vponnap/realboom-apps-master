package com.railcab.reports.execution.retry;

import java.time.Duration;
import java.time.LocalDateTime;

import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import com.railcab.reports.constants.EnumHelper.DeliveryStatus;
import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.constants.EnumHelper.RetryStatus;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.generation.metadata.repository.ReportsMetadataRepository;
import com.railcab.reports.execution.pipeline.ReportExecutionPipeline;
import com.railcab.reports.execution.queue.ReportLockService;
import com.railcab.reports.generation.metadata.ReportsMetadataStateMachine;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.generation.config.ReportConfigService;

/**
 * Handles retry flow for failed report executions.
 */
@Component
public class ReportRetryHandler {

    private final ReportsMetadataRepository reportsMetadataRepository;
    private final ReportExecutionPipeline pipeline;
    private final ReportConfigService configService;
    private final ReportLockService lockService;
    private final ReportRetryPolicy reportRetryPolicy;

    public ReportRetryHandler(ReportsMetadataRepository reportsMetadataRepository, @Lazy ReportExecutionPipeline pipeline,
                              ReportConfigService configService, ReportLockService lockService,
                              ReportRetryPolicy reportRetryPolicy) {
        this.reportsMetadataRepository = reportsMetadataRepository;
        this.pipeline = pipeline;
        this.configService = configService;
        this.lockService = lockService;
        this.reportRetryPolicy = reportRetryPolicy;
    }

    /**
     * Retries a failed report execution.
     */
    public void retryReport(String metadataId) {
        ReportsMetadata metadata = reportsMetadataRepository.findById(metadataId).orElse(null);
        if (metadata == null) {
            throw new IllegalArgumentException(ReportsConstants.ERR_METADATA_NOT_FOUND);
        }
        String lockKey = ReportsConstants.LOCK_KEY_PREFIX_REPORT_RETRY + metadata.getReportCode() + "_"
                + metadata.getReportVersion();
        if (!lockService.tryAcquire(lockKey, Duration.ofMinutes(60))) {
            throw new IllegalStateException(ReportsConstants.ERR_RETRY_IN_PROGRESS);
        }
        metadata.setRetryStatus(RetryStatus.RETRYING);
        if (metadata.getAttemptCount() >= metadata.getMaxRetries()) {
            metadata.setRetryStatus(RetryStatus.EXHAUSTED);
            metadata.setRetryable(false);
        }
        if (!reportRetryPolicy.canRetry(metadata)) {
            if (!Boolean.TRUE.equals(metadata.getRetryable())) {
                throw new IllegalStateException(ReportsConstants.ERR_REPORT_NOT_RETRYABLE);
            }
            throw new IllegalStateException(ReportsConstants.ERR_MAX_RETRY_EXCEEDED);
        }
        metadata.setAttemptCount(metadata.getAttemptCount() + 1);
        ReportsMetadataStateMachine.markInProgress(metadata);
        ReportsMetadataStateMachine.markDeliveryInProgress(metadata);
        ReportsMetadataStateMachine.clearFailure(metadata);
        metadata.setRetryStatus(RetryStatus.SUCCESS);
        metadata.setRetryable(false);
        metadata.setExecutionType("REPROCESS");
        reportsMetadataRepository.update(metadata);
        pipeline.executeReport(configService.loadConfig(metadata.getProductName()), configService.loadSpec(metadata.getReportCode(), metadata.getReportVersion(),metadata.getProductName()), metadata.getProductName(), LocalDateTime.now(), true, metadata);
    }
}
