package com.railcab.config.qa.adapter.out.mongo;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

import com.railcab.config.common.CommonConstants;
import com.railcab.config.qa.adapter.out.QaPersistenceConstants;
import com.railcab.config.qa.adapter.out.QaScenarioMapper;
import com.railcab.config.qa.domain.QaConstants;
import com.railcab.config.qa.domain.QaRun;
import com.railcab.config.qa.domain.QaRunFilter;
import com.railcab.config.qa.domain.QaRunRepository;
import com.railcab.config.qa.domain.QaRunSummary;

/** MongoDB implementation of {@link QaRunRepository}; active when {@code railcab.config.persistence.type=mongo}. */
@Repository
@ConditionalOnProperty(prefix = "railcab.config.persistence", name = "type", havingValue = "mongo")
public class QaRunMongoAdapter implements QaRunRepository {

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc(QaPersistenceConstants.FIELD_STARTED_AT),
            Sort.Order.asc(QaPersistenceConstants.FIELD_MONGO_ID));

    private final MongoTemplate mongo;

    public QaRunMongoAdapter(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    @Override
    public void save(QaRun run) {
        QaRunSummary s = run.summary();
        QaRunDocument d = new QaRunDocument();
        d.setId(s.id());
        d.setEnvironment(s.environment());
        d.setTags(s.tags());
        d.setStatus(s.status());
        d.setTotal(s.total());
        d.setPassed(s.passed());
        d.setFailed(s.failed());
        d.setSkipped(s.skipped());
        d.setDurationMs(s.durationMs());
        d.setStartedAt(s.startedAt());
        d.setJenkinsJob(s.jenkinsJob());
        d.setJenkinsBuildNumber(s.jenkinsBuildNumber());
        d.setJenkinsUrl(s.jenkinsUrl());
        d.setDocumentId(s.documentId());
        d.setCreatedAt(s.createdAt());
        d.setRelease(s.release());
        d.setSuite(s.suite());
        d.setWorkspace(s.workspace());
        d.setTestSetId(s.testSetId());
        d.setTriggeredBy(s.triggeredBy());
        d.setReportUrl(s.reportUrl());
        d.setScenarios(QaScenarioMapper.toMaps(run.scenarios()));
        mongo.save(d);
    }

    @Override
    public Optional<QaRunSummary> findByBuild(String environment, String jenkinsJob, int jenkinsBuildNumber,
                                              String workspace) {
        Query query = new Query(new Criteria().andOperator(buildCriteria(environment, jenkinsJob, jenkinsBuildNumber),
                workspaceCriteria(workspace)));
        query.fields().exclude(QaPersistenceConstants.FIELD_SCENARIOS);
        return Optional.ofNullable(mongo.findOne(query, QaRunDocument.class)).map(QaRunMongoAdapter::summary);
    }

    @Override
    public Optional<QaRunSummary> findAnyByBuild(String environment, String jenkinsJob, int jenkinsBuildNumber) {
        Query query = new Query(buildCriteria(environment, jenkinsJob, jenkinsBuildNumber)).with(NEWEST_FIRST).limit(1);
        query.fields().exclude(QaPersistenceConstants.FIELD_SCENARIOS);
        return Optional.ofNullable(mongo.findOne(query, QaRunDocument.class)).map(QaRunMongoAdapter::summary);
    }

    @Override
    public List<QaRunSummary> findSummaries(QaRunFilter filter, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), CommonConstants.MAX_LIST_SIZE);
        Query query = filter(filter).with(NEWEST_FIRST).skip((long) Math.max(page, 0) * safeSize).limit(safeSize);
        return summaries(query);
    }

    @Override
    public long count(QaRunFilter filter) {
        return mongo.count(filter(filter), QaRunDocument.class);
    }

    @Override
    public List<QaRunSummary> findRecent(QaRunFilter filter, int limit) {
        return summaries(filter(filter).with(NEWEST_FIRST).limit(Math.min(Math.max(limit, 1), CommonConstants.MAX_LIST_SIZE)));
    }

    @Override
    public List<QaRunSummary> findRecentByTestSets(Collection<String> testSetIds, int limit) {
        if (testSetIds.isEmpty()) {
            return List.of();
        }
        Query query = new Query(Criteria.where(QaPersistenceConstants.FIELD_TEST_SET_ID).in(testSetIds)).with(NEWEST_FIRST)
                .limit(Math.min(Math.max(limit, 1), CommonConstants.MAX_LIST_SIZE));
        return summaries(query);
    }

    @Override
    public Optional<QaRun> findById(String id) {
        return Optional.ofNullable(mongo.findById(id, QaRunDocument.class))
                .map(d -> new QaRun(summary(d), QaScenarioMapper.fromMaps(d.getScenarios())));
    }

    private List<QaRunSummary> summaries(Query query) {
        query.fields().exclude(QaPersistenceConstants.FIELD_SCENARIOS);
        return mongo.find(query, QaRunDocument.class).stream().map(QaRunMongoAdapter::summary).toList();
    }

    private static Criteria buildCriteria(String environment, String jenkinsJob, int jenkinsBuildNumber) {
        return Criteria.where(QaPersistenceConstants.FIELD_ENVIRONMENT).is(environment)
                .and(QaPersistenceConstants.FIELD_JENKINS_JOB).is(jenkinsJob)
                .and(QaPersistenceConstants.FIELD_JENKINS_BUILD_NUMBER).is(jenkinsBuildNumber);
    }

    /** Runs stored before workspaces existed have no workspace field and count as the API workspace. */
    private static Criteria workspaceCriteria(String workspace) {
        Criteria equal = Criteria.where(QaPersistenceConstants.FIELD_WORKSPACE).is(workspace);
        return QaConstants.DEFAULT_WORKSPACE.equals(workspace)
                ? new Criteria().orOperator(equal, Criteria.where(QaPersistenceConstants.FIELD_WORKSPACE).exists(false))
                : equal;
    }

    private static Query filter(QaRunFilter f) {
        List<Criteria> all = new ArrayList<>();
        if (f.environment() != null) {
            all.add(Criteria.where(QaPersistenceConstants.FIELD_ENVIRONMENT).is(f.environment()));
        }
        if (f.workspace() != null) {
            all.add(workspaceCriteria(f.workspace()));
        }
        if (f.suite() != null) {
            all.add(Criteria.where(QaPersistenceConstants.FIELD_SUITE).is(f.suite()));
        }
        if (f.release() != null) {
            all.add(Criteria.where(QaPersistenceConstants.FIELD_RELEASE).is(f.release()));
        }
        if (f.from() != null) {
            all.add(Criteria.where(QaPersistenceConstants.FIELD_STARTED_AT).gte(f.from()));
        }
        if (f.to() != null) {
            all.add(Criteria.where(QaPersistenceConstants.FIELD_STARTED_AT).lt(f.to()));
        }
        return all.isEmpty() ? new Query() : new Query(new Criteria().andOperator(all));
    }

    private static QaRunSummary summary(QaRunDocument d) {
        return new QaRunSummary(d.getId(), d.getEnvironment(), d.getTags(), d.getStatus(), d.getTotal(), d.getPassed(),
                d.getFailed(), d.getSkipped(), d.getDurationMs(), d.getStartedAt(), d.getJenkinsJob(),
                d.getJenkinsBuildNumber(), d.getJenkinsUrl(), d.getDocumentId(), d.getCreatedAt(),
                d.getRelease() == null ? QaConstants.LEGACY_RELEASE : d.getRelease(),
                d.getSuite() == null ? QaConstants.SUITE_OTHER : d.getSuite(),
                d.getWorkspace() == null ? QaConstants.DEFAULT_WORKSPACE : d.getWorkspace(), d.getTestSetId(),
                d.getTriggeredBy(), d.getReportUrl());
    }
}
