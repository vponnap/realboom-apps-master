package com.railcab.train.reportjob.repository;

import com.railcab.train.security.TenantAccess;
import com.railcab.train.common.PageResult;
import com.railcab.train.persistence.PageRequests;
import com.railcab.train.reportjob.ReportJobStatus;
import com.railcab.train.reportjob.persistence.ReportJob;
import com.railcab.train.reportjob.persistence.ReportJobResult;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

/** JPA implementation of {@link ReportJobRepository}; active when {@code railcab.train.persistence.type=postgres}. */
@Repository
@ConditionalOnProperty(prefix = "railcab.train.persistence", name = "type", havingValue = "postgres")
public class ReportJobJpaAdapter implements ReportJobRepository {

    private static final EnumSet<ReportJobStatus> ACTIVE = EnumSet.of(ReportJobStatus.QUEUED, ReportJobStatus.RUNNING);
    private static final EnumSet<ReportJobStatus> FINISHED = EnumSet.of(ReportJobStatus.COMPLETED, ReportJobStatus.FAILED);

    private final ReportJobJpaRepository jobs;
    private final ReportJobResultJpaRepository results;

    /**
     * Creates the adapter.
     *
     * @param jobs    the job repository
     * @param results the result repository
     */
    public ReportJobJpaAdapter(ReportJobJpaRepository jobs, ReportJobResultJpaRepository results) {
        this.jobs = jobs;
        this.results = results;
    }

    @Override
    public ReportJob save(ReportJob job) {
        if (job.getId() == null && job.getTenantId() == null) {
            job.setTenantId(TenantAccess.stamp());
        }
        return jobs.save(job);
    }

    @Override
    public Optional<ReportJob> findById(Long id) {
        return jobs.findById(id).filter(j -> TenantAccess.canSee(j.getTenantId()));
    }

    @Override
    public PageResult<ReportJob> findByRequestedBy(String requestedBy, int page, int size) {
        Sort newestFirst = Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"));
        return PageResult.from(jobs.findByRequestedBy(requestedBy, PageRequests.of(page, size, newestFirst)));
    }

    @Override
    public long countActiveByRequestedBy(String requestedBy) {
        return jobs.countByRequestedByAndStatusIn(requestedBy, ACTIVE);
    }

    @Override
    @Transactional
    public boolean claim(Long id, OffsetDateTime now) {
        return jobs.claim(id, now, ReportJobStatus.QUEUED, ReportJobStatus.RUNNING) == 1;
    }

    @Override
    public List<ReportJob> findByStatusUpdatedBefore(ReportJobStatus status, OffsetDateTime cutoff, int limit) {
        return jobs.findByStatusAndUpdatedAtBefore(status, cutoff,
                PageRequests.of(0, limit, Sort.by(Sort.Direction.ASC, "updatedAt")));
    }

    @Override
    public List<ReportJob> findDueForExpiry(OffsetDateTime now, int limit) {
        return jobs.findDue(FINISHED, now, PageRequests.of(0, limit, Sort.by(Sort.Direction.ASC, "expiresAt")));
    }

    @Override
    @Transactional
    public void deleteById(Long id) {
        results.deleteById(id);
        jobs.deleteById(id);
    }

    @Override
    public void saveResult(Long jobId, byte[] content) {
        ReportJobResult row = new ReportJobResult();
        row.setJobId(jobId);
        row.setContent(content);
        results.save(row);
    }

    @Override
    public Optional<byte[]> findResult(Long jobId) {
        return results.findById(jobId).map(ReportJobResult::getContent);
    }

    @Override
    public void deleteResult(Long jobId) {
        if (results.existsById(jobId)) {
            results.deleteById(jobId);
        }
    }
}
