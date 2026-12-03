package com.railcab.config.coverage.adapter.out.jpa;

import com.railcab.config.coverage.domain.CoverageConstants;
import com.railcab.config.coverage.adapter.out.CoveragePersistenceConstants;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.railcab.config.coverage.domain.CoverageRun;
import com.railcab.config.coverage.domain.CoverageRunRepository;
import com.railcab.config.coverage.domain.CoverageRunSummary;
import com.railcab.config.persistence.PageRequests;

/** JPA implementation of {@link CoverageRunRepository}; active when {@code railcab.config.persistence.type=postgres}. */
@Repository
@ConditionalOnProperty(prefix = "railcab.config.persistence", name = "type", havingValue = "postgres")
public class CoverageRunJpaAdapter implements CoverageRunRepository {

    /** Stable order shared by the list and the retention pass. */
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc(CoveragePersistenceConstants.FIELD_CREATED_AT),
            Sort.Order.asc(CoveragePersistenceConstants.FIELD_RUN_ID));

    private final CoverageRunJpaRepository jpa;

    public CoverageRunJpaAdapter(CoverageRunJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public void save(CoverageRun run) {
        CoverageRunSummary s = run.summary();
        CoverageRunEntity e = new CoverageRunEntity();
        e.setRunId(s.runId());
        e.setCreatedAt(s.createdAt());
        e.setUploadedBy(s.uploadedBy());
        e.setGitBranch(s.gitBranch());
        e.setGitCommit(s.gitCommit());
        e.setProjectCount(s.projectCount());
        e.setOkCount(s.okCount());
        e.setMissingCount(s.missingCount());
        e.setBelowFloorCount(s.belowFloorCount());
        e.setAtTargetCount(s.atTargetCount());
        e.setDocument(run.document());
        jpa.saveAndFlush(e);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CoverageRunSummary> findSummaries(int page, int size) {
        return jpa.findAllBy(PageRequests.of(page, size, NEWEST_FIRST)).stream()
                .map(r -> new CoverageRunSummary(r.getRunId(), r.getCreatedAt(), r.getUploadedBy(), r.getGitBranch(),
                        r.getGitCommit(), r.getProjectCount(), r.getOkCount(), r.getMissingCount(),
                        r.getBelowFloorCount(), r.getAtTargetCount()))
                .toList();
    }

    @Override
    public long count() {
        return jpa.count();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CoverageRun> findById(String runId) {
        return jpa.findById(runId).map(e -> new CoverageRun(new CoverageRunSummary(e.getRunId(), e.getCreatedAt(),
                e.getUploadedBy(), e.getGitBranch(), e.getGitCommit(), e.getProjectCount(), e.getOkCount(),
                e.getMissingCount(), e.getBelowFloorCount(), e.getAtTargetCount()), e.getDocument()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> newestRunIds(int limit) {
        // PageRequests caps at 1000, below keep + batch for a large retention setting, so build the request directly.
        return jpa.findRunIds(PageRequest.of(0, Math.min(Math.max(limit, 1), CoverageConstants.MAX_RUN_IDS), NEWEST_FIRST));
    }

    @Override
    @Transactional
    public int deleteByIds(Collection<String> runIds) {
        return runIds.isEmpty() ? 0 : jpa.deleteByRunIds(runIds);
    }
}
