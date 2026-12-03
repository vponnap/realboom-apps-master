package com.railcab.reports.generation.manual.queue.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.generation.manual.queue.MerchantReportJob;

/**
 * Store-agnostic port for {@link MerchantReportJob} persistence. Implemented by
 * {@code MerchantReportJobMongoRepositoryAdapter} (default, delegating to a single MongoDB
 * {@code findAndModify}) or {@code MerchantReportJobJpaRepositoryAdapter} (a portable
 * fetch-candidate-then-conditional-update-with-retry CAS loop -- no vendor-specific
 * {@code SELECT ... FOR UPDATE SKIP LOCKED} syntax), selected by
 * {@code railcab.reports.persistence.type} (mongo | jpa).
 */
public interface MerchantReportJobRepository {

    void insertAll(List<MerchantReportJob> jobs);

    /**
     * Atomically claims the oldest QUEUED job (sorted by queuedAt, then id) and flips it to
     * IN_PROGRESS, incrementing attemptCount and clearing completedAt/totalExecutionDurationMs/
     * failureReason/expiresAt. Returns empty if no job is currently claimable.
     */
    Optional<MerchantReportJob> claimNextQueuedJob();

    void markCompleted(String jobId, Instant completedAt, long durationMs, Instant expiresAt);

    void markFailed(String jobId, Instant completedAt, long durationMs, String failureReason, Instant expiresAt);

    void requeue(String jobId);

    void requeueStaleInProgressJobs(Instant staleBefore);

    boolean existsActiveByBatchId(String batchId);

    boolean existsFailedByBatchId(String batchId);

    long deleteByStatusAndCompletedAtBefore(ProcessingStatus status, Instant cutoff);
}
