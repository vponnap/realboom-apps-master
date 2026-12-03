package com.railcab.reports.generation.manual.queue;

import java.time.Instant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.generation.manual.queue.repository.MerchantReportBatchRepository;
import com.railcab.reports.generation.manual.queue.repository.MerchantReportJobRepository;

import com.railcab.reports.tenant.TenantSweeper;
import lombok.extern.slf4j.Slf4j;

@Component
@Slf4j
public class MerchantReportQueueCleanupWorker {

    private final MerchantReportJobRepository jobRepository;
    private final MerchantReportBatchRepository batchRepository;
    private final TenantSweeper tenantSweeper;

    @Value("${report.merchant.queue-cleanup.enabled:true}")
    private boolean enabled;

    @Value("${report.merchant.queue-cleanup.completed-retention-days:7}")
    private long completedRetentionDays;

    @Value("${report.merchant.queue-cleanup.failed-retention-days:30}")
    private long failedRetentionDays;

    public MerchantReportQueueCleanupWorker(MerchantReportJobRepository jobRepository,
                                            MerchantReportBatchRepository batchRepository,
                                            TenantSweeper tenantSweeper) {
        this.tenantSweeper = tenantSweeper;
        this.jobRepository = jobRepository;
        this.batchRepository = batchRepository;
    }

    @Scheduled(fixedDelayString = "${report.merchant.queue-cleanup.fixed-delay-ms:3600000}")
    public void cleanupOldQueueRecords() {
        if (!enabled) {
            return;
        }
        tenantSweeper.forEachTenant(tenantId -> {
            cleanupJobs(ProcessingStatus.SUCCESS, completedRetentionDays);
            cleanupJobs(ProcessingStatus.FAILED, failedRetentionDays);
            cleanupBatches(ProcessingStatus.SUCCESS, completedRetentionDays);
            cleanupBatches(ProcessingStatus.FAILED, failedRetentionDays);
        });
    }

    private void cleanupJobs(ProcessingStatus status, long retentionDays) {
        if (retentionDays <= 0) {
            return;
        }
        Instant cutoff = Instant.now().minusSeconds(retentionDays * 24 * 60 * 60);
        long deleted = jobRepository.deleteByStatusAndCompletedAtBefore(status, cutoff);
        if (deleted > 0) {
            log.info("Merchant report job cleanup completed | status={} | deleted={}", status, deleted);
        }
    }

    private void cleanupBatches(ProcessingStatus status, long retentionDays) {
        if (retentionDays <= 0) {
            return;
        }
        Instant cutoff = Instant.now().minusSeconds(retentionDays * 24 * 60 * 60);
        long deleted = batchRepository.deleteByStatusAndBuildCompletedAtBefore(status, cutoff);
        if (deleted > 0) {
            log.info("Merchant report batch cleanup completed | status={} | deleted={}", status, deleted);
        }
    }
}
