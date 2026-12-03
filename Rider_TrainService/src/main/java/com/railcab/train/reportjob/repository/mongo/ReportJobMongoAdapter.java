package com.railcab.train.reportjob.repository.mongo;

import com.railcab.train.persistence.mongo.TenantCriteria;
import com.railcab.train.security.TenantAccess;
import com.railcab.train.common.PageResult;
import com.railcab.train.persistence.PageRequests;
import com.railcab.train.persistence.mongo.MongoSequence;
import com.railcab.train.reportjob.ReportJobConstants;
import com.railcab.train.reportjob.ReportJobStatus;
import com.railcab.train.reportjob.persistence.ReportJob;
import com.railcab.train.reportjob.persistence.mongo.ReportJobDocument;
import com.railcab.train.reportjob.persistence.mongo.ReportJobResultDocument;
import com.railcab.train.reportjob.repository.ReportJobRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

/**
 * MongoDB implementation of {@link ReportJobRepository}; the default ({@code railcab.train.persistence.type=mongo}).
 * The claim is one conditional {@code updateFirst}, so exactly one instance wins a job.
 */
@Repository
@ConditionalOnProperty(prefix = "railcab.train.persistence", name = "type", havingValue = "mongo", matchIfMissing = true)
public class ReportJobMongoAdapter implements ReportJobRepository {

    private static final String STATUS = "status";

    private final MongoTemplate mongo;
    private final MongoSequence sequence;

    /**
     * Creates the adapter.
     *
     * @param mongo    the Mongo template
     * @param sequence the id sequence
     */
    public ReportJobMongoAdapter(MongoTemplate mongo, MongoSequence sequence) {
        this.mongo = mongo;
        this.sequence = sequence;
    }

    @Override
    public ReportJob save(ReportJob job) {
        if (job.getId() == null && job.getTenantId() == null) {
            job.setTenantId(TenantAccess.stamp());
        }
        ReportJobDocument doc = toDocument(job);
        if (job.getId() == null) {
            doc.setId(sequence.next(ReportJobConstants.JOB_COLLECTION));
            doc = mongo.insert(doc);
        } else {
            doc = mongo.save(doc);
        }
        job.setId(doc.getId());
        job.setVersion(doc.getVersion());
        return job;
    }

    @Override
    public Optional<ReportJob> findById(Long id) {
        return Optional.ofNullable(mongo.findById(id, ReportJobDocument.class)).map(ReportJobMongoAdapter::toEntity)
                .filter(j -> TenantAccess.canSee(j.getTenantId()));
    }

    @Override
    public PageResult<ReportJob> findByRequestedBy(String requestedBy, int page, int size) {
        Query filter = new Query(TenantCriteria.and(Criteria.where("requested_by").is(requestedBy), TenantCriteria.SNAKE_FIELD));
        long total = mongo.count(filter, ReportJobDocument.class);
        Pageable pageable = PageRequests.of(page, size,
                Sort.by(Sort.Direction.DESC, "created_at").and(Sort.by(Sort.Direction.DESC, "_id")));
        List<ReportJob> content = mongo.find(filter.with(pageable), ReportJobDocument.class).stream()
                .map(ReportJobMongoAdapter::toEntity).toList();
        return PageResult.from(new PageImpl<>(content, pageable, total));
    }

    @Override
    public long countActiveByRequestedBy(String requestedBy) {
        return mongo.count(new Query(Criteria.where("requested_by").is(requestedBy)
                .and(STATUS).in(ReportJobStatus.QUEUED, ReportJobStatus.RUNNING)), ReportJobDocument.class);
    }

    @Override
    public boolean claim(Long id, OffsetDateTime now) {
        Instant at = now.toInstant();
        Query query = new Query(Criteria.where("_id").is(id).and(STATUS).is(ReportJobStatus.QUEUED));
        Update update = new Update().set(STATUS, ReportJobStatus.RUNNING).set("started_at", at)
                .set("updated_at", at).inc("version", 1L);
        return mongo.updateFirst(query, update, ReportJobDocument.class).getModifiedCount() == 1;
    }

    @Override
    public List<ReportJob> findByStatusUpdatedBefore(ReportJobStatus status, OffsetDateTime cutoff, int limit) {
        Query query = new Query(Criteria.where(STATUS).is(status).and("updated_at").lt(cutoff.toInstant()))
                .with(Sort.by(Sort.Direction.ASC, "updated_at")).limit(PageRequests.of(0, limit).getPageSize());
        return mongo.find(query, ReportJobDocument.class).stream().map(ReportJobMongoAdapter::toEntity).toList();
    }

    @Override
    public List<ReportJob> findDueForExpiry(OffsetDateTime now, int limit) {
        Query query = new Query(Criteria.where(STATUS).in(ReportJobStatus.COMPLETED, ReportJobStatus.FAILED)
                .and("expires_at").lt(now.toInstant()))
                .with(Sort.by(Sort.Direction.ASC, "expires_at")).limit(PageRequests.of(0, limit).getPageSize());
        return mongo.find(query, ReportJobDocument.class).stream().map(ReportJobMongoAdapter::toEntity).toList();
    }

    @Override
    public void deleteById(Long id) {
        deleteResult(id);
        mongo.remove(new Query(Criteria.where("_id").is(id)), ReportJobDocument.class);
    }

    @Override
    public void saveResult(Long jobId, byte[] content) {
        ReportJobResultDocument doc = new ReportJobResultDocument();
        doc.setJobId(jobId);
        doc.setContent(content);
        mongo.save(doc);
    }

    @Override
    public Optional<byte[]> findResult(Long jobId) {
        return Optional.ofNullable(mongo.findById(jobId, ReportJobResultDocument.class))
                .map(ReportJobResultDocument::getContent);
    }

    @Override
    public void deleteResult(Long jobId) {
        mongo.remove(new Query(Criteria.where("_id").is(jobId)), ReportJobResultDocument.class);
    }

    private static ReportJobDocument toDocument(ReportJob j) {
        ReportJobDocument d = new ReportJobDocument();
        d.setId(j.getId());
        d.setVersion(j.getVersion());
        d.setKind(j.getKind());
        d.setFormat(j.getFormat());
        d.setFromDate(j.getFromDate());
        d.setToDate(j.getToDate());
        d.setGrouping(j.getGrouping());
        d.setStatus(j.getStatus());
        d.setTenantId(j.getTenantId());
        d.setRequestedBy(j.getRequestedBy());
        d.setCreatedAt(toInstant(j.getCreatedAt()));
        d.setUpdatedAt(toInstant(j.getUpdatedAt()));
        d.setStartedAt(toInstant(j.getStartedAt()));
        d.setCompletedAt(toInstant(j.getCompletedAt()));
        d.setExpiresAt(toInstant(j.getExpiresAt()));
        d.setResultFileName(j.getResultFileName());
        d.setResultContentType(j.getResultContentType());
        d.setResultSizeBytes(j.getResultSizeBytes());
        d.setFailureReason(j.getFailureReason());
        return d;
    }

    private static ReportJob toEntity(ReportJobDocument d) {
        ReportJob j = new ReportJob();
        j.setId(d.getId());
        j.setVersion(d.getVersion());
        j.setKind(d.getKind());
        j.setFormat(d.getFormat());
        j.setFromDate(d.getFromDate());
        j.setToDate(d.getToDate());
        j.setGrouping(d.getGrouping());
        j.setStatus(d.getStatus());
        j.setTenantId(d.getTenantId());
        j.setRequestedBy(d.getRequestedBy());
        j.setCreatedAt(toOffset(d.getCreatedAt()));
        j.setUpdatedAt(toOffset(d.getUpdatedAt()));
        j.setStartedAt(toOffset(d.getStartedAt()));
        j.setCompletedAt(toOffset(d.getCompletedAt()));
        j.setExpiresAt(toOffset(d.getExpiresAt()));
        j.setResultFileName(d.getResultFileName());
        j.setResultContentType(d.getResultContentType());
        j.setResultSizeBytes(d.getResultSizeBytes());
        j.setFailureReason(d.getFailureReason());
        return j;
    }

    private static Instant toInstant(OffsetDateTime t) {
        return t == null ? null : t.toInstant();
    }

    private static OffsetDateTime toOffset(Instant t) {
        return t == null ? null : t.atOffset(ZoneOffset.UTC);
    }
}
