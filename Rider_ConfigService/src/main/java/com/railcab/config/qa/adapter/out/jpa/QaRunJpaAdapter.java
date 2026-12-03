package com.railcab.config.qa.adapter.out.jpa;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.railcab.config.qa.adapter.out.QaPaging;
import com.railcab.config.qa.domain.QaConstants;
import com.railcab.config.qa.adapter.out.QaPersistenceConstants;
import com.railcab.config.qa.adapter.out.QaScenarioMapper;
import com.railcab.config.qa.domain.QaRun;
import com.railcab.config.qa.domain.QaRunFilter;
import com.railcab.config.qa.domain.QaRunRepository;
import com.railcab.config.qa.domain.QaRunSummary;

/** JPA implementation of {@link QaRunRepository}; active when {@code railcab.config.persistence.type=postgres}. */
@Repository
@ConditionalOnProperty(prefix = "railcab.config.persistence", name = "type", havingValue = "postgres")
public class QaRunJpaAdapter implements QaRunRepository {

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc(QaPersistenceConstants.FIELD_STARTED_AT),
            Sort.Order.asc(QaPersistenceConstants.FIELD_ID));

    private final QaRunJpaRepository jpa;

    public QaRunJpaAdapter(QaRunJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    @Transactional
    public void save(QaRun run) {
        QaRunSummary s = run.summary();
        QaRunEntity e = new QaRunEntity();
        e.setId(s.id());
        e.setEnvironment(s.environment());
        e.setTags(s.tags());
        e.setStatus(s.status());
        e.setTotal(s.total());
        e.setPassed(s.passed());
        e.setFailed(s.failed());
        e.setSkipped(s.skipped());
        e.setDurationMs(s.durationMs());
        e.setStartedAt(s.startedAt());
        e.setJenkinsJob(s.jenkinsJob());
        e.setJenkinsBuildNumber(s.jenkinsBuildNumber());
        e.setJenkinsUrl(s.jenkinsUrl());
        e.setDocumentId(s.documentId());
        e.setCreatedAt(s.createdAt());
        e.setRelease(s.release());
        e.setSuite(s.suite());
        e.setWorkspace(s.workspace());
        e.setTestSetId(s.testSetId());
        e.setTriggeredBy(s.triggeredBy());
        e.setReportUrl(s.reportUrl());
        e.setScenarios(QaScenarioMapper.toMaps(run.scenarios()));
        jpa.saveAndFlush(e);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<QaRunSummary> findByBuild(String environment, String jenkinsJob, int jenkinsBuildNumber,
                                              String workspace) {
        return jpa.findByEnvironmentAndJenkinsJobAndJenkinsBuildNumberAndWorkspace(environment, jenkinsJob,
                jenkinsBuildNumber, workspace).map(QaRunJpaAdapter::summary);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<QaRunSummary> findAnyByBuild(String environment, String jenkinsJob, int jenkinsBuildNumber) {
        return jpa.findFirstByEnvironmentAndJenkinsJobAndJenkinsBuildNumberOrderByStartedAtDesc(environment, jenkinsJob,
                jenkinsBuildNumber).map(QaRunJpaAdapter::summary);
    }

    @Override
    @Transactional(readOnly = true)
    public List<QaRunSummary> findSummaries(QaRunFilter filter, int page, int size) {
        return summaries(QaRunSpecifications.of(filter), QaPaging.of(page, size, NEWEST_FIRST, QaConstants.MAX_PAGE_SIZE));
    }

    @Override
    @Transactional(readOnly = true)
    public long count(QaRunFilter filter) {
        return jpa.count(QaRunSpecifications.of(filter));
    }

    @Override
    @Transactional(readOnly = true)
    public List<QaRunSummary> findRecent(QaRunFilter filter, int limit) {
        return summaries(QaRunSpecifications.of(filter), QaPaging.of(0, limit, NEWEST_FIRST, QaConstants.MAX_OVERVIEW_RUNS));
    }

    @Override
    @Transactional(readOnly = true)
    public List<QaRunSummary> findRecentByTestSets(Collection<String> testSetIds, int limit) {
        if (testSetIds.isEmpty()) {
            return List.of();
        }
        return summaries(QaRunSpecifications.testSetIn(testSetIds), QaPaging.of(0, limit, NEWEST_FIRST, QaConstants.MAX_OVERVIEW_RUNS));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<QaRun> findById(String id) {
        return jpa.findById(id).map(e -> new QaRun(new QaRunSummary(e.getId(), e.getEnvironment(), e.getTags(),
                e.getStatus(), e.getTotal(), e.getPassed(), e.getFailed(), e.getSkipped(), e.getDurationMs(),
                e.getStartedAt(), e.getJenkinsJob(), e.getJenkinsBuildNumber(), e.getJenkinsUrl(), e.getDocumentId(),
                e.getCreatedAt(), e.getRelease(), e.getSuite(), e.getWorkspace(), e.getTestSetId(), e.getTriggeredBy(),
                e.getReportUrl()),
                QaScenarioMapper.fromMaps(e.getScenarios())));
    }

    private List<QaRunSummary> summaries(org.springframework.data.jpa.domain.Specification<QaRunEntity> spec,
                                         Pageable pageable) {
        return jpa.findBy(spec, q -> q.as(QaRunSummaryRow.class).page(pageable)).getContent().stream()
                .map(QaRunJpaAdapter::summary).toList();
    }

    private static QaRunSummary summary(QaRunSummaryRow r) {
        return new QaRunSummary(r.getId(), r.getEnvironment(), r.getTags(), r.getStatus(), r.getTotal(),
                r.getPassed(), r.getFailed(), r.getSkipped(), r.getDurationMs(), r.getStartedAt(), r.getJenkinsJob(),
                r.getJenkinsBuildNumber(), r.getJenkinsUrl(), r.getDocumentId(), r.getCreatedAt(), r.getRelease(),
                r.getSuite(), r.getWorkspace(), r.getTestSetId(), r.getTriggeredBy(), r.getReportUrl());
    }
}
