package com.railcab.config.coverage.adapter.out.mongo;

import com.railcab.config.coverage.domain.CoverageConstants;
import com.railcab.config.coverage.adapter.out.CoveragePersistenceConstants;
import com.railcab.config.common.CommonConstants;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

import com.railcab.config.coverage.domain.CoverageRun;
import com.railcab.config.coverage.domain.CoverageRunRepository;
import com.railcab.config.coverage.domain.CoverageRunSummary;

/** MongoDB implementation of {@link CoverageRunRepository}; active when {@code railcab.config.persistence.type=mongo}. */
@Repository
@ConditionalOnProperty(prefix = "railcab.config.persistence", name = "type", havingValue = "mongo")
public class CoverageRunMongoAdapter implements CoverageRunRepository {

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc(CoveragePersistenceConstants.FIELD_CREATED_AT),
            Sort.Order.asc(CoveragePersistenceConstants.FIELD_MONGO_ID));

    private final MongoTemplate mongo;

    public CoverageRunMongoAdapter(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    @Override
    public void save(CoverageRun run) {
        CoverageRunSummary s = run.summary();
        CoverageRunDocument d = new CoverageRunDocument();
        d.setRunId(s.runId());
        d.setCreatedAt(s.createdAt());
        d.setUploadedBy(s.uploadedBy());
        d.setGitBranch(s.gitBranch());
        d.setGitCommit(s.gitCommit());
        d.setProjectCount(s.projectCount());
        d.setOkCount(s.okCount());
        d.setMissingCount(s.missingCount());
        d.setBelowFloorCount(s.belowFloorCount());
        d.setAtTargetCount(s.atTargetCount());
        d.setDocument(run.document());
        mongo.insert(d);
    }

    @Override
    public List<CoverageRunSummary> findSummaries(int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), CommonConstants.MAX_LIST_SIZE);
        Query query = new Query().with(NEWEST_FIRST).skip((long) Math.max(page, 0) * safeSize).limit(safeSize);
        query.fields().exclude(CoveragePersistenceConstants.FIELD_DOCUMENT);
        return mongo.find(query, CoverageRunDocument.class).stream().map(CoverageRunMongoAdapter::summary).toList();
    }

    @Override
    public long count() {
        return mongo.count(new Query(), CoverageRunDocument.class);
    }

    @Override
    public Optional<CoverageRun> findById(String runId) {
        CoverageRunDocument d = mongo.findById(runId, CoverageRunDocument.class);
        return Optional.ofNullable(d).map(x -> new CoverageRun(summary(x), x.getDocument()));
    }

    @Override
    public List<String> newestRunIds(int limit) {
        Query query = new Query().with(NEWEST_FIRST).limit(Math.min(Math.max(limit, 1), CoverageConstants.MAX_RUN_IDS));
        query.fields().include(CoveragePersistenceConstants.FIELD_MONGO_ID);
        return mongo.find(query, CoverageRunDocument.class).stream().map(CoverageRunDocument::getRunId).toList();
    }

    @Override
    public int deleteByIds(Collection<String> runIds) {
        if (runIds.isEmpty()) {
            return 0;
        }
        return (int) mongo.remove(new Query(Criteria.where(CoveragePersistenceConstants.FIELD_MONGO_ID).in(runIds)), CoverageRunDocument.class)
                .getDeletedCount();
    }

    private static CoverageRunSummary summary(CoverageRunDocument d) {
        return new CoverageRunSummary(d.getRunId(), d.getCreatedAt(), d.getUploadedBy(), d.getGitBranch(),
                d.getGitCommit(), d.getProjectCount(), d.getOkCount(), d.getMissingCount(), d.getBelowFloorCount(),
                d.getAtTargetCount());
    }
}
