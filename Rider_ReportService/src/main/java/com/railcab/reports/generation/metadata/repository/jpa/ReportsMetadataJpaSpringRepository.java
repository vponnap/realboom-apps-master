package com.railcab.reports.generation.metadata.repository.jpa;

import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.EnumHelper.RetryStatus;
import com.railcab.reports.generation.metadata.persistence.jpa.ReportsMetadataEntity;

/**
 * Deliberately has no {@code @Modifying} bulk-update methods: every field lives twice on
 * {@link ReportsMetadataEntity} (once as a flat query/filter column, once inside the
 * {@code payload} JSON blob that adapter callers actually read back), so every mutation goes
 * through {@code save()} after updating both in Java -- a raw JPQL bulk UPDATE would touch only
 * the flat columns and leave the payload blob stale. See
 * {@code ReportsMetadataJpaRepositoryAdapter}.
 */
public interface ReportsMetadataJpaSpringRepository extends JpaRepository<ReportsMetadataEntity, String> {

    List<ReportsMetadataEntity> findByProcessingStatusOrderByQueuedAtAscIdAsc(ProcessingStatus status,
            Pageable pageable);

    List<ReportsMetadataEntity> findByProcessingStatusAndExecutionStartTimeLessThan(ProcessingStatus status,
            Instant executionStartTimeBefore);

    List<ReportsMetadataEntity> findByProcessingStatusAndExecutionStartTimeIsNullAndQueuedAtLessThan(
            ProcessingStatus status, Instant queuedAtBefore);

    boolean existsByProcessingStatusAndProductNameAndReportCode(ProcessingStatus status, String productName,
            String reportCode);

    long countByProcessingStatusAndReportFormat(ProcessingStatus status, ReportFormatEnum format);

    List<ReportsMetadataEntity> findByRetryableAndRetryStatus(Boolean retryable, RetryStatus retryStatus);

    List<ReportsMetadataEntity> findByQueuedAtGreaterThanEqualAndQueuedAtLessThan(Instant fromInclusive, Instant toExclusive);
}
