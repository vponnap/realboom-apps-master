package com.railcab.config.qa.adapter.out.jpa;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.railcab.config.qa.adapter.out.QaPaging;
import com.railcab.config.qa.adapter.out.QaHistoryMapper;
import com.railcab.config.qa.adapter.out.QaPersistenceConstants;
import com.railcab.config.qa.domain.QaConstants;
import com.railcab.config.qa.domain.QaFacetRow;
import com.railcab.config.qa.domain.QaStatusCounts;
import com.railcab.config.qa.domain.QaTestCase;
import com.railcab.config.qa.domain.QaTestCaseFilter;
import com.railcab.config.qa.domain.QaTestCaseRepository;
import com.railcab.config.qa.domain.QaTestCaseSlice;

/** JPA implementation of {@link QaTestCaseRepository}; active when {@code railcab.config.persistence.type=postgres}. */
@Repository
@ConditionalOnProperty(prefix = "railcab.config.persistence", name = "type", havingValue = "postgres")
public class QaTestCaseJpaAdapter implements QaTestCaseRepository {

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc(QaPersistenceConstants.FIELD_LAST_RUN_AT),
            Sort.Order.asc(QaPersistenceConstants.FIELD_ID));

    private final QaTestCaseJpaRepository jpa;

    public QaTestCaseJpaAdapter(QaTestCaseJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    @Transactional(readOnly = true)
    public List<QaTestCase> findByKeys(String workspace, String environment, Collection<String> testKeys) {
        if (testKeys.isEmpty()) {
            return List.of();
        }
        return jpa.findByWorkspaceAndEnvironmentAndTestKeyIn(workspace, environment, testKeys).stream()
                .map(QaTestCaseJpaAdapter::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<QaTestCase> findByKeysInWorkspace(String workspace, Collection<String> testKeys) {
        if (testKeys.isEmpty()) {
            return List.of();
        }
        return jpa.findByWorkspaceAndTestKeyIn(workspace, testKeys).stream().map(QaTestCaseJpaAdapter::toDomain).toList();
    }

    @Override
    @Transactional
    public void saveAll(Collection<QaTestCase> testCases) {
        jpa.saveAllAndFlush(testCases.stream().map(QaTestCaseJpaAdapter::toEntity).toList());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<QaTestCase> findById(String id) {
        return jpa.findById(id).map(QaTestCaseJpaAdapter::toDomain);
    }

    @Override
    @Transactional
    public boolean deleteById(String id) {
        if (!jpa.existsById(id)) {
            return false;
        }
        jpa.deleteById(id);
        return true;
    }

    @Override
    @Transactional(readOnly = true)
    public QaTestCaseSlice search(QaTestCaseFilter filter, int page, int size) {
        Page<QaTestCaseEntity> result = jpa.findAll(QaTestCaseSpecifications.of(filter),
                QaPaging.of(page, size, NEWEST_FIRST, QaConstants.MAX_EXPORT_ROWS));
        return new QaTestCaseSlice(result.getContent().stream().map(QaTestCaseJpaAdapter::toDomain).toList(),
                result.getTotalElements());
    }

    @Override
    @Transactional(readOnly = true)
    public QaStatusCounts counts(QaTestCaseFilter filter) {
        return new QaStatusCounts(
                jpa.count(QaTestCaseSpecifications.withStatus(filter, QaConstants.STATUS_PASSED)),
                jpa.count(QaTestCaseSpecifications.withStatus(filter, QaConstants.STATUS_FAILED)),
                jpa.count(QaTestCaseSpecifications.withStatus(filter, QaConstants.STATUS_SKIPPED)));
    }

    @Override
    @Transactional(readOnly = true)
    public List<QaTestCase> findForAnalysis(QaTestCaseFilter filter, int limit) {
        return jpa.findAll(QaTestCaseSpecifications.of(filter), QaPaging.of(0, limit, NEWEST_FIRST, QaConstants.MAX_ANALYSIS_ROWS)).getContent()
                .stream().map(QaTestCaseJpaAdapter::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<QaFacetRow> findFacetRows(String workspace, int limit) {
        return jpa.findByWorkspace(workspace, QaPaging.of(0, limit, Sort.unsorted(), QaConstants.MAX_ANALYSIS_ROWS)).stream()
                .map(v -> new QaFacetRow(v.getModule(), v.getSubModule(), v.getEnvironment())).toList();
    }

    private static QaTestCaseEntity toEntity(QaTestCase c) {
        QaTestCaseEntity e = new QaTestCaseEntity();
        e.setId(c.id());
        e.setWorkspace(c.workspace());
        e.setEnvironment(c.environment());
        e.setTcId(c.tcId());
        e.setTestKey(c.testKey());
        e.setName(c.name());
        e.setApp(c.app());
        e.setModule(c.module());
        e.setSubModule(c.subModule());
        e.setSuites(QaPersistenceConstants.SUITE_SEPARATOR + String.join(QaPersistenceConstants.SUITE_SEPARATOR, c.suites())
                + QaPersistenceConstants.SUITE_SEPARATOR);
        e.setLatestStatus(c.latestStatus());
        e.setRunCount(c.runCount());
        e.setPassCount(c.passCount());
        e.setFailCount(c.failCount());
        e.setSkipCount(c.skipCount());
        e.setLastDurationMs(c.lastDurationMs());
        e.setLastRunAt(c.lastRunAt());
        e.setLastRunId(c.lastRunId());
        e.setLastRelease(c.lastRelease());
        e.setLastReportUrl(c.lastReportUrl());
        e.setLastFailureMessage(c.lastFailureMessage());
        e.setFailureCategory(c.failureCategory());
        e.setFirstSeenAt(c.firstSeenAt());
        e.setHistory(QaHistoryMapper.toMaps(c.history()));
        return e;
    }

    private static QaTestCase toDomain(QaTestCaseEntity e) {
        List<String> suites = Arrays.stream(e.getSuites().split(QaPersistenceConstants.SUITE_SEPARATOR))
                .filter(s -> !s.isBlank()).toList();
        return new QaTestCase(e.getId(), e.getWorkspace(), e.getEnvironment(), e.getTcId(), e.getTestKey(), e.getName(),
                e.getApp(), e.getModule(), e.getSubModule(), suites, e.getLatestStatus(), e.getRunCount(),
                e.getPassCount(), e.getFailCount(), e.getSkipCount(), e.getLastDurationMs(), e.getLastRunAt(),
                e.getLastRunId(), e.getLastRelease(), e.getLastReportUrl(), e.getLastFailureMessage(), e.getFailureCategory(),
                e.getFirstSeenAt(), QaHistoryMapper.fromMaps(e.getHistory()));
    }
}
