package com.railcab.reports.execution.retry;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.railcab.reports.constants.EnumHelper.RetryStatus;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.generation.metadata.repository.ReportsMetadataRepository;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.generation.config.ReportConfigService;
import com.railcab.reports.generation.orchestration.ReportGenerationOrchestrator;

import lombok.RequiredArgsConstructor;
import com.railcab.reports.tenant.TenantSweeper;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
@RequiredArgsConstructor
public class ReportRetryScheduler {

    private final ReportsMetadataRepository reportsMetadataRepository;
    @Lazy
    private final ReportGenerationOrchestrator schedulerService;
    private final ReportConfigService reportConfigService;
    private final TenantSweeper tenantSweeper;

    @Scheduled(fixedDelayString = ReportsConstants.RETRY_SCHEDULER_INTERVAL_PROP)
    public void retryFailedReports() {
        log.info(ReportsConstants.LOG_RETRY_SCHEDULER_TRIGGERED);
        tenantSweeper.forEachTenant(tenantId -> retryFailedReportsOfCurrentTenant());
    }

    private void retryFailedReportsOfCurrentTenant() {
        List<ReportsMetadata> retryCandidates = reportsMetadataRepository.findRetryCandidates();
        if (retryCandidates.isEmpty()) {
            log.info(ReportsConstants.LOG_RETRY_NONE_FOUND);
            return;
        }
        for (ReportsMetadata metadata : retryCandidates) {
            try {
                retrySingleReport(metadata);
            } catch (Exception e) {
                log.error(ReportsConstants.LOG_RETRY_FAILED, metadata.getId(), e);
            }
        }
    }

    private void retrySingleReport(ReportsMetadata metadata) {
        log.info(ReportsConstants.LOG_RETRYING_REPORT, metadata.getId(), metadata.getAttemptCount() + 1,
                metadata.getMaxRetries());
        // ---- update retry state BEFORE execution ----
        metadata.setAttemptCount(metadata.getAttemptCount() + 1);
        metadata.setRetryStatus(RetryStatus.IN_PROGRESS);
//        metadata.setLastRetryAt(Instant.now());
        reportsMetadataRepository.update(metadata);
        // ---- reload config + spec ----
        ReportsConfiguration config = reportConfigService.loadConfig(metadata.getProductName());
        ReportSpec spec = reportConfigService.loadSpec(metadata.getReportCode(), metadata.getReportVersion(),metadata.getProductName());
        if (config == null || spec == null) {
            markRetryExhausted(metadata, ReportsConstants.ERR_MISSING_CONFIG_OR_SPEC);
            return;
        }
        // ---- re-execute ---- skip cron check
        schedulerService.executeReport(config, spec, metadata.getProductName(), LocalDateTime.now(), true,metadata);
    }

    private void markRetryExhausted(ReportsMetadata metadata, String reason) {
        metadata.setRetryStatus(RetryStatus.EXHAUSTED);
        metadata.setRetryable(false);
        metadata.setFailureReason(reason);
        reportsMetadataRepository.update(metadata);
        log.warn(ReportsConstants.LOG_RETRY_EXHAUSTED, metadata.getId(), reason);
    }
}
