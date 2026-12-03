package com.railcab.reports.generation.manual.queue.repository;

import java.time.Instant;
import java.util.Optional;

import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.generation.manual.queue.MerchantReportBatch;

/**
 * Store-agnostic port for {@link MerchantReportBatch} persistence. Mirrors
 * {@link MerchantReportJobRepository}'s claim strategy for the JPA adapter.
 */
public interface MerchantReportBatchRepository {

    MerchantReportBatch insert(MerchantReportBatch batch);

    Optional<MerchantReportBatch> findById(String id);

    /**
     * Atomically claims the oldest QUEUED batch with selectionType=ALL (sorted by createdAt,
     * then id) and flips it to IN_PROGRESS, setting buildStartedAt.
     */
    Optional<MerchantReportBatch> claimNextQueuedAllBatch();

    /**
     * Updates build-progress fields. Any parameter left null leaves that field unchanged, except
     * {@code totalMerchants}/{@code queuedMerchants} which are absolute values (the caller
     * computes the new total from the in-memory batch it already holds -- safe because only the
     * worker that exclusively claimed this batch ever updates it).
     */
    void updateBatchProgress(String batchId, String buildCursorMerchantId, Integer totalMerchants,
            Integer queuedMerchants, ProcessingStatus status, Instant buildCompletedAt, Instant expiresAt);

    boolean existsByIdAndStatus(String id, ProcessingStatus status);

    void updateExpiresAtIfStatus(String batchId, ProcessingStatus status, Instant expiresAt);

    long deleteByStatusAndBuildCompletedAtBefore(ProcessingStatus status, Instant cutoff);
}
