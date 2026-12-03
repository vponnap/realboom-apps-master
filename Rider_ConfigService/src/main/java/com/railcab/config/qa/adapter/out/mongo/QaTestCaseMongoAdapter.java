package com.railcab.config.qa.adapter.out.mongo;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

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

/** MongoDB implementation of {@link QaTestCaseRepository}; active when {@code railcab.config.persistence.type=mongo}. */
@Repository
@ConditionalOnProperty(prefix = "railcab.config.persistence", name = "type", havingValue = "mongo")
public class QaTestCaseMongoAdapter implements QaTestCaseRepository {

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc(QaPersistenceConstants.FIELD_LAST_RUN_AT),
            Sort.Order.asc(QaPersistenceConstants.FIELD_MONGO_ID));

    private final MongoTemplate mongo;

    public QaTestCaseMongoAdapter(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    @Override
    public List<QaTestCase> findByKeys(String workspace, String environment, Collection<String> testKeys) {
        if (testKeys.isEmpty()) {
            return List.of();
        }
        Query query = new Query(Criteria.where(QaPersistenceConstants.FIELD_WORKSPACE).is(workspace)
                .and(QaPersistenceConstants.FIELD_ENVIRONMENT).is(environment)
                .and(QaPersistenceConstants.FIELD_TEST_KEY).in(testKeys));
        return mongo.find(query, QaTestCaseDocument.class).stream().map(QaTestCaseMongoAdapter::toDomain).toList();
    }

    @Override
    public List<QaTestCase> findByKeysInWorkspace(String workspace, Collection<String> testKeys) {
        if (testKeys.isEmpty()) {
            return List.of();
        }
        Query query = new Query(Criteria.where(QaPersistenceConstants.FIELD_WORKSPACE).is(workspace)
                .and(QaPersistenceConstants.FIELD_TEST_KEY).in(testKeys));
        return mongo.find(query, QaTestCaseDocument.class).stream().map(QaTestCaseMongoAdapter::toDomain).toList();
    }

    @Override
    public void saveAll(Collection<QaTestCase> testCases) {
        testCases.forEach(c -> mongo.save(toDocument(c)));
    }

    @Override
    public Optional<QaTestCase> findById(String id) {
        return Optional.ofNullable(mongo.findById(id, QaTestCaseDocument.class)).map(QaTestCaseMongoAdapter::toDomain);
    }

    @Override
    public boolean deleteById(String id) {
        return mongo.remove(new Query(Criteria.where(QaPersistenceConstants.FIELD_MONGO_ID).is(id)),
                QaTestCaseDocument.class).getDeletedCount() > 0;
    }

    @Override
    public QaTestCaseSlice search(QaTestCaseFilter filter, int page, int size) {
        int safeSize = QaPaging.limit(size, QaConstants.MAX_EXPORT_ROWS);
        Query query = filter(filter, true);
        long total = mongo.count(query, QaTestCaseDocument.class);
        query.with(NEWEST_FIRST).skip((long) Math.max(page, 0) * safeSize).limit(safeSize);
        return new QaTestCaseSlice(mongo.find(query, QaTestCaseDocument.class).stream()
                .map(QaTestCaseMongoAdapter::toDomain).toList(), total);
    }

    @Override
    public QaStatusCounts counts(QaTestCaseFilter filter) {
        return new QaStatusCounts(count(filter, QaConstants.STATUS_PASSED), count(filter, QaConstants.STATUS_FAILED),
                count(filter, QaConstants.STATUS_SKIPPED));
    }

    @Override
    public List<QaTestCase> findForAnalysis(QaTestCaseFilter filter, int limit) {
        Query query = filter(filter, true).with(NEWEST_FIRST)
                .limit(Math.min(Math.max(limit, 1), QaConstants.MAX_ANALYSIS_ROWS));
        return mongo.find(query, QaTestCaseDocument.class).stream().map(QaTestCaseMongoAdapter::toDomain).toList();
    }

    @Override
    public List<QaFacetRow> findFacetRows(String workspace, int limit) {
        Query query = new Query(Criteria.where(QaPersistenceConstants.FIELD_WORKSPACE).is(workspace))
                .limit(Math.min(Math.max(limit, 1), QaConstants.MAX_ANALYSIS_ROWS));
        query.fields().include(QaPersistenceConstants.FIELD_MODULE, QaPersistenceConstants.FIELD_SUB_MODULE,
                QaPersistenceConstants.FIELD_ENVIRONMENT);
        return mongo.find(query, QaTestCaseDocument.class).stream()
                .map(d -> new QaFacetRow(d.getModule(), d.getSubModule(), d.getEnvironment())).toList();
    }

    private long count(QaTestCaseFilter filter, String status) {
        Query query = filter(filter, false);
        query.addCriteria(Criteria.where(QaPersistenceConstants.FIELD_LATEST_STATUS).is(status));
        return mongo.count(query, QaTestCaseDocument.class);
    }

    private static Query filter(QaTestCaseFilter f, boolean withStatus) {
        List<Criteria> all = new ArrayList<>();
        all.add(Criteria.where(QaPersistenceConstants.FIELD_WORKSPACE).is(f.workspace()));
        if (f.environment() != null) {
            all.add(Criteria.where(QaPersistenceConstants.FIELD_ENVIRONMENT).is(f.environment()));
        }
        if (f.suite() != null) {
            all.add(Criteria.where(QaPersistenceConstants.FIELD_SUITES).is(f.suite()));
        }
        if (f.module() != null) {
            all.add(Criteria.where(QaPersistenceConstants.FIELD_MODULE).is(f.module()));
        }
        if (f.subModule() != null) {
            all.add(Criteria.where(QaPersistenceConstants.FIELD_SUB_MODULE).is(f.subModule()));
        }
        if (withStatus && f.status() != null) {
            all.add(Criteria.where(QaPersistenceConstants.FIELD_LATEST_STATUS).is(f.status()));
        }
        if (f.release() != null) {
            all.add(Criteria.where(QaPersistenceConstants.FIELD_LAST_RELEASE).is(f.release()));
        }
        if (f.from() != null) {
            all.add(Criteria.where(QaPersistenceConstants.FIELD_LAST_RUN_AT).gte(f.from()));
        }
        if (f.to() != null) {
            all.add(Criteria.where(QaPersistenceConstants.FIELD_LAST_RUN_AT).lt(f.to()));
        }
        if (f.q() != null) {
            Pattern text = Pattern.compile(Pattern.quote(f.q()), Pattern.CASE_INSENSITIVE);
            all.add(new Criteria().orOperator(Criteria.where(QaPersistenceConstants.FIELD_NAME).regex(text),
                    Criteria.where(QaPersistenceConstants.FIELD_TEST_KEY).regex(text),
                    Criteria.where(QaPersistenceConstants.FIELD_TC_ID).regex(text)));
        }
        return new Query(new Criteria().andOperator(all));
    }

    private static QaTestCaseDocument toDocument(QaTestCase c) {
        QaTestCaseDocument d = new QaTestCaseDocument();
        d.setId(c.id());
        d.setWorkspace(c.workspace());
        d.setEnvironment(c.environment());
        d.setTcId(c.tcId());
        d.setTestKey(c.testKey());
        d.setName(c.name());
        d.setApp(c.app());
        d.setModule(c.module());
        d.setSubModule(c.subModule());
        d.setSuites(c.suites());
        d.setLatestStatus(c.latestStatus());
        d.setRunCount(c.runCount());
        d.setPassCount(c.passCount());
        d.setFailCount(c.failCount());
        d.setSkipCount(c.skipCount());
        d.setLastDurationMs(c.lastDurationMs());
        d.setLastRunAt(c.lastRunAt());
        d.setLastRunId(c.lastRunId());
        d.setLastRelease(c.lastRelease());
        d.setLastReportUrl(c.lastReportUrl());
        d.setLastFailureMessage(c.lastFailureMessage());
        d.setFailureCategory(c.failureCategory());
        d.setFirstSeenAt(c.firstSeenAt());
        d.setHistory(QaHistoryMapper.toMaps(c.history()));
        return d;
    }

    private static QaTestCase toDomain(QaTestCaseDocument d) {
        return new QaTestCase(d.getId(), d.getWorkspace(), d.getEnvironment(), d.getTcId(), d.getTestKey(), d.getName(),
                d.getApp(), d.getModule(), d.getSubModule(), d.getSuites() == null ? List.of() : d.getSuites(),
                d.getLatestStatus(), d.getRunCount(), d.getPassCount(), d.getFailCount(), d.getSkipCount(),
                d.getLastDurationMs(), d.getLastRunAt(), d.getLastRunId(), d.getLastRelease(), d.getLastReportUrl(), d.getLastFailureMessage(),
                d.getFailureCategory(), d.getFirstSeenAt(), QaHistoryMapper.fromMaps(d.getHistory()));
    }
}
