package com.railcab.reports.generation.manual.queue.repository.jpa;

import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.generation.manual.queue.persistence.jpa.MerchantReportBatchEntity;

public interface MerchantReportBatchJpaSpringRepository extends JpaRepository<MerchantReportBatchEntity, String> {

    List<MerchantReportBatchEntity> findByStatusAndSelectionTypeOrderByCreatedAtAscIdAsc(ProcessingStatus status,
            String selectionType, Pageable pageable);

    @Modifying
    @Query("UPDATE MerchantReportBatchEntity b SET b.status = :inProgress, b.buildStartedAt = :now "
            + "WHERE b.id = :id AND b.status = :queued")
    int claimById(@Param("id") String id, @Param("now") Instant now, @Param("queued") ProcessingStatus queued,
            @Param("inProgress") ProcessingStatus inProgress);

    boolean existsByIdAndStatus(String id, ProcessingStatus status);

    long deleteByStatusAndBuildCompletedAtBefore(ProcessingStatus status, Instant cutoff);
}
