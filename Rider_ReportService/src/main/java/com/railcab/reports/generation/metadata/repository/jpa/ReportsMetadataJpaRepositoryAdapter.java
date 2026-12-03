package com.railcab.reports.generation.metadata.repository.jpa;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Repository;

import com.railcab.reports.constants.EnumHelper.FileStatusEnum;
import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.EnumHelper.RetryStatus;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.generation.metadata.persistence.jpa.ReportsMetadataEntity;
import com.railcab.reports.generation.metadata.repository.ReportsMetadataRepository;

/**
 * JPA adapter. Every mutation fetches the full entity, updates both the flat filter columns and
 * the payload blob together, then saves -- see the javadoc on
 * {@link ReportsMetadataJpaSpringRepository} for why raw JPQL bulk updates aren't used here. The
 * single-row claim CAS relies on {@code @Version} optimistic locking (candidate found QUEUED but
 * concurrently claimed by another worker before this save commits throws
 * {@link ObjectOptimisticLockingFailureException}, treated the same as "0 rows affected" in the
 * Mongo/other-queue adapters -- move on to the next candidate).
 */
@Repository
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "jpa")
public class ReportsMetadataJpaRepositoryAdapter implements ReportsMetadataRepository {

    private static final int CLAIM_SCAN_LIMIT = 25;

    private final ReportsMetadataJpaSpringRepository springRepository;

    public ReportsMetadataJpaRepositoryAdapter(ReportsMetadataJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public ReportsMetadata save(ReportsMetadata metadata) {
        return toDomain(springRepository.save(toEntity(metadata)));
    }

    /**
     * Fetches the existing row (if any) and copies the new fields onto it, rather than building
     * a fresh {@link ReportsMetadataEntity} via {@code toEntity}: with {@code @Version} present,
     * Hibernate treats any entity instance whose version field is null as new/transient
     * regardless of its id, so saving a freshly-built entity for an update would attempt an
     * INSERT against an id that already exists. Loading first preserves the real current version.
     */
    @Override
    public ReportsMetadata update(ReportsMetadata metadata) {
        ReportsMetadataEntity entity = (metadata.getId() != null
                ? springRepository.findById(metadata.getId()).orElse(null)
                : null);
        if (entity == null) {
            entity = toEntity(metadata);
        } else {
            applyFields(entity, metadata);
        }
        return toDomain(springRepository.save(entity));
    }

    @Override
    public Optional<ReportsMetadata> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    @Override
    public void requeueStaleInProgressJobs(Instant staleBefore) {
        List<ReportsMetadataEntity> stale = new ArrayList<>();
        stale.addAll(springRepository.findByProcessingStatusAndExecutionStartTimeLessThan(
                ProcessingStatus.IN_PROGRESS, staleBefore));
        stale.addAll(springRepository.findByProcessingStatusAndExecutionStartTimeIsNullAndQueuedAtLessThan(
                ProcessingStatus.IN_PROGRESS, staleBefore));
        Instant now = Instant.now();
        for (ReportsMetadataEntity entity : stale) {
            entity.setProcessingStatus(ProcessingStatus.QUEUED);
            entity.setQueuedAt(now);
            entity.setExecutionStartTime(null);
            ReportsMetadata payload = entity.getPayload();
            payload.setProcessingStatus(ProcessingStatus.QUEUED);
            payload.setFileStatus(FileStatusEnum.NOT_STARTED);
            payload.setQueuedAt(now);
            payload.setExecutionStartTime(null);
            payload.setExecutionEndTime(null);
            payload.setTotalExecutionDurationMs(null);
            payload.setFailureReason(null);
            payload.setFailureCode(null);
            entity.setPayload(payload);
            try {
                springRepository.save(entity);
            } catch (ObjectOptimisticLockingFailureException ignored) {
                // Another worker mutated this job concurrently; leave it for the next sweep.
            }
        }
    }

    @Override
    public Optional<ReportsMetadata> claimNextQueuedJob(int scanLimit, ClaimEligibility eligibility) {
        List<ReportsMetadataEntity> candidates = springRepository.findByProcessingStatusOrderByQueuedAtAscIdAsc(
                ProcessingStatus.QUEUED, PageRequest.of(0, Math.max(1, scanLimit)));
        for (ReportsMetadataEntity candidate : candidates) {
            if (!eligibility.isEligible(toDomain(candidate))) {
                continue;
            }
            Optional<ReportsMetadata> claimed = claimQueuedById(candidate.getId());
            if (claimed.isPresent()) {
                return claimed;
            }
        }
        return Optional.empty();
    }

    private Optional<ReportsMetadata> claimQueuedById(String id) {
        try {
            Optional<ReportsMetadataEntity> found = springRepository.findById(id);
            if (found.isEmpty()) {
                return Optional.empty();
            }
            ReportsMetadataEntity entity = found.get();
            if (entity.getProcessingStatus() != ProcessingStatus.QUEUED) {
                return Optional.empty();
            }
            Instant now = Instant.now();
            entity.setProcessingStatus(ProcessingStatus.IN_PROGRESS);
            entity.setExecutionStartTime(now);
            ReportsMetadata payload = entity.getPayload();
            payload.setProcessingStatus(ProcessingStatus.IN_PROGRESS);
            payload.setFileStatus(FileStatusEnum.IN_PROGRESS);
            payload.setExecutionStartTime(now);
            entity.setPayload(payload);
            ReportsMetadataEntity saved = springRepository.save(entity);
            return Optional.of(toDomain(saved));
        } catch (ObjectOptimisticLockingFailureException ex) {
            return Optional.empty();
        }
    }

    @Override
    public void requeueInProgressById(String id) {
        springRepository.findById(id).ifPresent(entity -> {
            if (entity.getProcessingStatus() != ProcessingStatus.IN_PROGRESS) {
                return;
            }
            Instant now = Instant.now();
            entity.setProcessingStatus(ProcessingStatus.QUEUED);
            entity.setQueuedAt(now);
            ReportsMetadata payload = entity.getPayload();
            payload.setProcessingStatus(ProcessingStatus.QUEUED);
            payload.setFileStatus(FileStatusEnum.NOT_STARTED);
            payload.setQueuedAt(now);
            entity.setPayload(payload);
            try {
                springRepository.save(entity);
            } catch (ObjectOptimisticLockingFailureException ignored) {
                // Job state moved on concurrently; nothing to compensate for anymore.
            }
        });
    }

    @Override
    public boolean existsActiveInProgressByProductAndReportCode(String productName, String reportCode) {
        return springRepository.existsByProcessingStatusAndProductNameAndReportCode(ProcessingStatus.IN_PROGRESS,
                productName, reportCode);
    }

    @Override
    public long countInProgressByFormat(ReportFormatEnum format) {
        return springRepository.countByProcessingStatusAndReportFormat(ProcessingStatus.IN_PROGRESS, format);
    }

    @Override
    public List<ReportsMetadata> findRetryCandidates() {
        return springRepository.findByRetryableAndRetryStatus(true, RetryStatus.ELIGIBLE).stream()
                .map(this::toDomain)
                .filter(m -> m.getAttemptCount() != null && m.getMaxRetries() != null
                        && m.getAttemptCount() < m.getMaxRetries())
                .toList();
    }

    private ReportsMetadata toDomain(ReportsMetadataEntity entity) {
        ReportsMetadata metadata = entity.getPayload();
        metadata.setId(entity.getId());
        return metadata;
    }

    private ReportsMetadataEntity toEntity(ReportsMetadata metadata) {
        ReportsMetadataEntity entity = new ReportsMetadataEntity();
        entity.setId(metadata.getId());
        applyFields(entity, metadata);
        return entity;
    }

    private void applyFields(ReportsMetadataEntity entity, ReportsMetadata metadata) {
        entity.setProcessingStatus(metadata.getProcessingStatus());
        entity.setQueuedAt(metadata.getQueuedAt());
        entity.setExecutionStartTime(metadata.getExecutionStartTime());
        entity.setProductName(metadata.getProductName());
        entity.setReportCode(metadata.getReportCode());
        entity.setReportFormat(metadata.getReportFormat());
        entity.setRetryable(metadata.getRetryable());
        entity.setRetryStatus(metadata.getRetryStatus());
        entity.setAttemptCount(metadata.getAttemptCount());
        entity.setMaxRetries(metadata.getMaxRetries());
        entity.setPayload(metadata);
    }

    @Override
    public List<ReportsMetadata> findQueuedBetween(Instant fromInclusive, Instant toExclusive) {
        return springRepository.findByQueuedAtGreaterThanEqualAndQueuedAtLessThan(fromInclusive, toExclusive).stream()
                .map(this::toDomain)
                .toList();
    }
}
