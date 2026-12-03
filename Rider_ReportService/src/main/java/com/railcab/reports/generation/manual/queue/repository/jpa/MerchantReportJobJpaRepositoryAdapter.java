package com.railcab.reports.generation.manual.queue.repository.jpa;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.generation.manual.queue.MerchantReportJob;
import com.railcab.reports.generation.manual.queue.persistence.jpa.MerchantReportJobEntity;
import com.railcab.reports.generation.manual.queue.repository.MerchantReportJobRepository;

/**
 * JPA adapter. {@link #claimNextQueuedJob()} implements the same "claim" semantics as the
 * Mongo adapter's single {@code findAndModify}, but as a portable fetch-candidates then
 * conditional-update-with-retry loop (no vendor-specific {@code SKIP LOCKED} syntax): fetch the
 * oldest few QUEUED candidates, try a WHERE-guarded UPDATE on each in order, and use the first
 * one whose update actually affected a row (0 rows affected means another worker claimed it
 * first, so move to the next candidate).
 */
@Repository
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "jpa")
public class MerchantReportJobJpaRepositoryAdapter implements MerchantReportJobRepository {

    private static final int CLAIM_CANDIDATE_BATCH_SIZE = 10;

    private final MerchantReportJobJpaSpringRepository springRepository;

    public MerchantReportJobJpaRepositoryAdapter(MerchantReportJobJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public void insertAll(List<MerchantReportJob> jobs) {
        if (jobs == null || jobs.isEmpty()) {
            return;
        }
        springRepository.saveAll(jobs.stream().map(this::toEntity).toList());
    }

    @Override
    public Optional<MerchantReportJob> claimNextQueuedJob() {
        List<MerchantReportJobEntity> candidates = springRepository.findByStatusOrderByQueuedAtAscIdAsc(
                ProcessingStatus.QUEUED, PageRequest.of(0, CLAIM_CANDIDATE_BATCH_SIZE));
        Instant now = Instant.now();
        for (MerchantReportJobEntity candidate : candidates) {
            int updated = springRepository.claimById(candidate.getId(), now, ProcessingStatus.QUEUED,
                    ProcessingStatus.IN_PROGRESS);
            if (updated > 0) {
                return springRepository.findById(candidate.getId()).map(this::toDomain);
            }
        }
        return Optional.empty();
    }

    @Override
    public void markCompleted(String jobId, Instant completedAt, long durationMs, Instant expiresAt) {
        springRepository.markCompleted(jobId, completedAt, durationMs, expiresAt, ProcessingStatus.SUCCESS);
    }

    @Override
    public void markFailed(String jobId, Instant completedAt, long durationMs, String failureReason, Instant expiresAt) {
        springRepository.markFailed(jobId, completedAt, durationMs, failureReason, expiresAt, ProcessingStatus.FAILED);
    }

    @Override
    public void requeue(String jobId) {
        springRepository.requeue(jobId, Instant.now(), ProcessingStatus.QUEUED);
    }

    @Override
    public void requeueStaleInProgressJobs(Instant staleBefore) {
        springRepository.requeueStaleInProgress(staleBefore, Instant.now(), ProcessingStatus.QUEUED,
                ProcessingStatus.IN_PROGRESS);
    }

    @Override
    public boolean existsActiveByBatchId(String batchId) {
        return springRepository.existsByBatchIdAndStatusIn(batchId,
                List.of(ProcessingStatus.QUEUED, ProcessingStatus.IN_PROGRESS));
    }

    @Override
    public boolean existsFailedByBatchId(String batchId) {
        return springRepository.existsByBatchIdAndStatus(batchId, ProcessingStatus.FAILED);
    }

    @Override
    public long deleteByStatusAndCompletedAtBefore(ProcessingStatus status, Instant cutoff) {
        return springRepository.deleteByStatusAndCompletedAtBefore(status, cutoff);
    }

    private MerchantReportJob toDomain(MerchantReportJobEntity entity) {
        MerchantReportJob job = new MerchantReportJob();
        job.setId(entity.getId());
        job.setBatchId(entity.getBatchId());
        job.setProductName(entity.getProductName());
        job.setReportName(entity.getReportName());
        job.setReportCode(entity.getReportCode());
        job.setMerchantId(entity.getMerchantId());
        job.setStatus(entity.getStatus());
        job.setQueuedAt(entity.getQueuedAt());
        job.setStartedAt(entity.getStartedAt());
        job.setCompletedAt(entity.getCompletedAt());
        job.setTotalExecutionDurationMs(entity.getTotalExecutionDurationMs());
        job.setExpiresAt(entity.getExpiresAt());
        job.setAttemptCount(entity.getAttemptCount());
        job.setFailureReason(entity.getFailureReason());
        return job;
    }

    private MerchantReportJobEntity toEntity(MerchantReportJob job) {
        return MerchantReportJobEntity.builder()
                .id(job.getId())
                .batchId(job.getBatchId())
                .productName(job.getProductName())
                .reportName(job.getReportName())
                .reportCode(job.getReportCode())
                .merchantId(job.getMerchantId())
                .status(job.getStatus())
                .queuedAt(job.getQueuedAt())
                .startedAt(job.getStartedAt())
                .completedAt(job.getCompletedAt())
                .totalExecutionDurationMs(job.getTotalExecutionDurationMs())
                .expiresAt(job.getExpiresAt())
                .attemptCount(job.getAttemptCount())
                .failureReason(job.getFailureReason())
                .build();
    }
}
