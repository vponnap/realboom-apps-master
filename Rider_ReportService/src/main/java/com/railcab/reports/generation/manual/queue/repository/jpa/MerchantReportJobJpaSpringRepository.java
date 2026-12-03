package com.railcab.reports.generation.manual.queue.repository.jpa;

import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.generation.manual.queue.persistence.jpa.MerchantReportJobEntity;

public interface MerchantReportJobJpaSpringRepository extends JpaRepository<MerchantReportJobEntity, String> {

    List<MerchantReportJobEntity> findByStatusOrderByQueuedAtAscIdAsc(ProcessingStatus status, Pageable pageable);

    /** Conditional CAS update -- returns affected-row count (0 means another worker already claimed it). */
    @Modifying
    @Query("UPDATE MerchantReportJobEntity j SET j.status = :inProgress, j.startedAt = :now, "
            + "j.attemptCount = COALESCE(j.attemptCount, 0) + 1, j.completedAt = null, "
            + "j.totalExecutionDurationMs = null, j.failureReason = null, j.expiresAt = null "
            + "WHERE j.id = :id AND j.status = :queued")
    int claimById(@Param("id") String id, @Param("now") Instant now, @Param("queued") ProcessingStatus queued,
            @Param("inProgress") ProcessingStatus inProgress);

    @Modifying
    @Query("UPDATE MerchantReportJobEntity j SET j.status = :success, j.completedAt = :completedAt, "
            + "j.totalExecutionDurationMs = :durationMs, j.failureReason = null, j.expiresAt = :expiresAt "
            + "WHERE j.id = :id")
    void markCompleted(@Param("id") String id, @Param("completedAt") Instant completedAt,
            @Param("durationMs") long durationMs, @Param("expiresAt") Instant expiresAt,
            @Param("success") ProcessingStatus success);

    @Modifying
    @Query("UPDATE MerchantReportJobEntity j SET j.status = :failed, j.completedAt = :completedAt, "
            + "j.totalExecutionDurationMs = :durationMs, j.failureReason = :failureReason, j.expiresAt = :expiresAt "
            + "WHERE j.id = :id")
    void markFailed(@Param("id") String id, @Param("completedAt") Instant completedAt,
            @Param("durationMs") long durationMs, @Param("failureReason") String failureReason,
            @Param("expiresAt") Instant expiresAt, @Param("failed") ProcessingStatus failed);

    @Modifying
    @Query("UPDATE MerchantReportJobEntity j SET j.status = :queued, j.queuedAt = :queuedAt, j.startedAt = null, "
            + "j.completedAt = null, j.totalExecutionDurationMs = null, j.failureReason = null, j.expiresAt = null "
            + "WHERE j.id = :id")
    void requeue(@Param("id") String id, @Param("queuedAt") Instant queuedAt, @Param("queued") ProcessingStatus queued);

    @Modifying
    @Query("UPDATE MerchantReportJobEntity j SET j.status = :queued, j.queuedAt = :queuedAt, j.startedAt = null, "
            + "j.completedAt = null, j.totalExecutionDurationMs = null, j.failureReason = null, j.expiresAt = null "
            + "WHERE j.status = :inProgress AND j.startedAt < :staleBefore")
    int requeueStaleInProgress(@Param("staleBefore") Instant staleBefore, @Param("queuedAt") Instant queuedAt,
            @Param("queued") ProcessingStatus queued, @Param("inProgress") ProcessingStatus inProgress);

    boolean existsByBatchIdAndStatusIn(String batchId, List<ProcessingStatus> statuses);

    boolean existsByBatchIdAndStatus(String batchId, ProcessingStatus status);

    long deleteByStatusAndCompletedAtBefore(ProcessingStatus status, Instant cutoff);
}
