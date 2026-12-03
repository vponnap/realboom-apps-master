package com.railcab.reports.generation.manual.queue;

import java.time.Instant;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.generation.manual.ManualReportExecutionService;
import com.railcab.reports.generation.manual.queue.repository.MerchantReportBatchRepository;
import com.railcab.reports.generation.manual.queue.repository.MerchantReportJobRepository;

import com.railcab.reports.tenant.TenantSweeper;
import lombok.extern.slf4j.Slf4j;

@Component
@Slf4j
public class MerchantReportJobWorker {

    private final MerchantReportJobRepository jobRepository;
    private final MerchantReportBatchRepository batchRepository;
    private final ManualReportExecutionService manualReportExecutionService;
    private final Executor merchantReportExecutor;
    private final TenantSweeper tenantSweeper;
    private final AtomicBoolean polling = new AtomicBoolean(false);
    private final AtomicInteger activeJobs = new AtomicInteger(0);

    @Value("${report.merchant.worker.enabled:true}")
    private boolean enabled;

    @Value("${report.merchant.worker.max-active-jobs:1}")
    private int maxActiveJobs;

    @Value("${report.merchant.worker.stale-in-progress-timeout-ms:7200000}")
    private long staleInProgressTimeoutMs;

    @Value("${report.merchant.queue-cleanup.completed-retention-days:7}")
    private long completedRetentionDays;

    @Value("${report.merchant.queue-cleanup.failed-retention-days:30}")
    private long failedRetentionDays;

    public MerchantReportJobWorker(MerchantReportJobRepository jobRepository,
                                   MerchantReportBatchRepository batchRepository,
                                   ManualReportExecutionService manualReportExecutionService,
                                   @Qualifier(ReportsConstants.BEAN_MERCHANT_REPORT_EXECUTOR) Executor merchantReportExecutor,
                                   TenantSweeper tenantSweeper) {
        this.tenantSweeper = tenantSweeper;
        this.jobRepository = jobRepository;
        this.batchRepository = batchRepository;
        this.manualReportExecutionService = manualReportExecutionService;
        this.merchantReportExecutor = merchantReportExecutor;
    }

    @Scheduled(fixedDelayString = "${report.merchant.worker.fixed-delay-ms:5000}")
    public void processQueuedMerchantJobs() {
        if (!enabled || !polling.compareAndSet(false, true)) {
            return;
        }
        try {
            tenantSweeper.forEachTenant(tenantId -> {
                requeueStaleInProgressJobs();
                while (activeJobs.get() < maxActiveJobs) {
                    MerchantReportJob job = claimNextJob();
                    if (job == null) {
                        return;
                    }
                    submit(job);
                }
            });
        } catch (Exception ex) {
            log.error("Merchant report job worker failed", ex);
        } finally {
            polling.set(false);
        }
    }

    private MerchantReportJob claimNextJob() {
        return jobRepository.claimNextQueuedJob().orElse(null);
    }

    private void submit(MerchantReportJob job) {
        activeJobs.incrementAndGet();
        try {
            CompletableFuture.runAsync(() -> runJob(job), merchantReportExecutor)
                    .whenComplete((ignored, throwable) -> activeJobs.decrementAndGet());
        } catch (RejectedExecutionException ex) {
            activeJobs.decrementAndGet();
            requeue(job.getId());
            throw ex;
        }
    }

    private void runJob(MerchantReportJob job) {
        try {
            MerchantReportBatch batch = batchRepository.findById(job.getBatchId()).orElse(null);
            if (batch == null) {
                throw new IllegalStateException("Merchant report batch not found: " + job.getBatchId());
            }
            manualReportExecutionService.executeMerchantReportJob(batch.getRequest(), batch.getReportSpec(),
                    batch.getUsername(), job.getMerchantId(), job.getBatchId(), job.getQueuedAt(), job.getStartedAt(),
                    job.getAttemptCount());
            markCompleted(job);
        } catch (Exception ex) {
            markFailed(job, ex);
            log.error("Merchant report job failed | jobId={} | batchId={} | merchantId={}",
                    job.getId(), job.getBatchId(), job.getMerchantId(), ex);
        }
    }

    private void markCompleted(MerchantReportJob job) {
        Instant now = Instant.now();
        long durationMs = durationMs(job.getStartedAt(), now);
        Instant expiresAt = computeExpiry(now, completedRetentionDays);
        jobRepository.markCompleted(job.getId(), now, durationMs, expiresAt);
        expireBatchIfAllJobsDone(job.getBatchId());
    }

    private void markFailed(MerchantReportJob job, Exception ex) {
        Instant now = Instant.now();
        long durationMs = durationMs(job.getStartedAt(), now);
        Instant expiresAt = computeExpiry(now, failedRetentionDays);
        jobRepository.markFailed(job.getId(), now, durationMs, ex.getMessage(), expiresAt);
        expireBatchIfAllJobsDone(job.getBatchId());
    }

    private void requeue(String id) {
        jobRepository.requeue(id);
    }

    private void requeueStaleInProgressJobs() {
        if (staleInProgressTimeoutMs <= 0) {
            return;
        }
        Instant staleBefore = Instant.now().minusMillis(staleInProgressTimeoutMs);
        jobRepository.requeueStaleInProgressJobs(staleBefore);
    }

    private void expireBatchIfAllJobsDone(String batchId) {
        if (!batchRepository.existsByIdAndStatus(batchId, ProcessingStatus.SUCCESS)) {
            return;
        }
        if (jobRepository.existsActiveByBatchId(batchId)) {
            return;
        }
        long retentionDays = jobRepository.existsFailedByBatchId(batchId) ? failedRetentionDays : completedRetentionDays;
        Instant expiresAt = computeExpiry(Instant.now(), retentionDays);
        batchRepository.updateExpiresAtIfStatus(batchId, ProcessingStatus.SUCCESS, expiresAt);
    }

    private Instant computeExpiry(Instant now, long retentionDays) {
        if (retentionDays <= 0) {
            return null;
        }
        return now.plusSeconds(retentionDays * 24 * 60 * 60);
    }

    private long durationMs(Instant startedAt, Instant completedAt) {
        if (startedAt == null || completedAt == null) {
            return 0L;
        }
        return Math.max(0L, Duration.between(startedAt, completedAt).toMillis());
    }
}
