package com.railcab.train.reportjob.repository;

import com.railcab.train.reportjob.ReportJobStatus;
import com.railcab.train.reportjob.persistence.ReportJob;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;

/** Spring Data repository behind {@link ReportJobJpaAdapter}. */
public interface ReportJobJpaRepository extends JpaRepository<ReportJob, Long> {

    /** One requester's jobs. */
    @Query(value = "select j from ReportJob j where j.requestedBy = :requestedBy and (:#{T(com.railcab.train.security.TenantAccess).unrestricted()} = true "
            + "or j.tenantId is null or j.tenantId = :#{T(com.railcab.train.security.TenantAccess).tenantId()})",
            countQuery = "select count(j) from ReportJob j where j.requestedBy = :requestedBy and (:#{T(com.railcab.train.security.TenantAccess).unrestricted()} = true "
                    + "or j.tenantId is null or j.tenantId = :#{T(com.railcab.train.security.TenantAccess).tenantId()})")
    Page<ReportJob> findByRequestedBy(@Param("requestedBy") String requestedBy, Pageable pageable);

    /** Count of a requester's jobs in the given statuses. */
    long countByRequestedByAndStatusIn(String requestedBy, Collection<ReportJobStatus> statuses);

    /** Jobs in a status not updated since the cutoff (the pageable carries the sort and limit). */
    List<ReportJob> findByStatusAndUpdatedAtBefore(ReportJobStatus status, OffsetDateTime cutoff, Pageable pageable);

    /** Finished jobs whose retention has passed (the pageable carries the sort and limit). */
    @Query("select j from ReportJob j where j.status in :statuses and j.expiresAt < :now")
    List<ReportJob> findDue(@Param("statuses") Collection<ReportJobStatus> statuses, @Param("now") OffsetDateTime now,
                            Pageable pageable);

    /** One-shot, race-free QUEUED to RUNNING transition. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update ReportJob j set j.status = :running, j.startedAt = :now, j.updatedAt = :now, "
            + "j.version = j.version + 1 where j.id = :id and j.status = :queued")
    int claim(@Param("id") Long id, @Param("now") OffsetDateTime now, @Param("queued") ReportJobStatus queued,
              @Param("running") ReportJobStatus running);
}
