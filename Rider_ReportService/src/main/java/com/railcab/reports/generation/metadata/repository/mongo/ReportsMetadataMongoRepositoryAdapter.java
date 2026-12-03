package com.railcab.reports.generation.metadata.repository.mongo;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

import com.railcab.reports.constants.EnumHelper.FileStatusEnum;
import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.EnumHelper.RetryStatus;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.generation.metadata.repository.ReportsMetadataRepository;
import com.railcab.reports.mongo.ReportsMongoTemplate;

@Repository
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "mongo", matchIfMissing = true)
public class ReportsMetadataMongoRepositoryAdapter implements ReportsMetadataRepository {

    private final ReportsMongoTemplate<ReportsMetadata> reportsMongoTemplate;
    private final MongoTemplate mongoTemplate;

    public ReportsMetadataMongoRepositoryAdapter(ReportsMongoTemplate<ReportsMetadata> reportsMongoTemplate,
            @Qualifier("mongoTemplate") MongoTemplate mongoTemplate) {
        this.reportsMongoTemplate = reportsMongoTemplate;
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public ReportsMetadata save(ReportsMetadata metadata) {
        return reportsMongoTemplate.createRecord(metadata);
    }

    @Override
    public ReportsMetadata update(ReportsMetadata metadata) {
        return reportsMongoTemplate.updateRecord(metadata, ReportsMetadata.class);
    }

    @Override
    public Optional<ReportsMetadata> findById(String id) {
        ReportsMetadata metadata = mongoTemplate.findById(id, ReportsMetadata.class);
        if (metadata == null && org.bson.types.ObjectId.isValid(id)) {
            // Historical documents may have been inserted with a native ObjectId _id even
            // though the domain id field is typed String; retry matching on that id shape.
            Query objectIdQuery = Query.query(Criteria.where(ReportsConstants.ID).is(new org.bson.types.ObjectId(id)));
            metadata = mongoTemplate.findOne(objectIdQuery, ReportsMetadata.class);
        }
        return Optional.ofNullable(metadata);
    }

    @Override
    public void requeueStaleInProgressJobs(Instant staleBefore) {
        Criteria staleStartedJob = Criteria.where(ReportsConstants.FIELD_EXECUTION_START_TIME).lt(staleBefore);
        Criteria staleClaimWithoutStart = new Criteria().andOperator(
                Criteria.where(ReportsConstants.FIELD_EXECUTION_START_TIME).is(null),
                Criteria.where("queuedAt").lt(staleBefore));
        Query query = new Query(new Criteria().andOperator(
                Criteria.where("processingStatus").is(ProcessingStatus.IN_PROGRESS),
                Criteria.where("queuedAt").exists(true),
                new Criteria().orOperator(staleStartedJob, staleClaimWithoutStart)));
        Update update = new Update()
                .set("processingStatus", ProcessingStatus.QUEUED)
                .set("fileStatus", FileStatusEnum.NOT_STARTED)
                .set("queuedAt", Instant.now())
                .unset(ReportsConstants.FIELD_EXECUTION_START_TIME)
                .unset("executionEndTime")
                .unset("totalExecutionDurationMs")
                .unset("failureReason")
                .unset("failureCode");
        mongoTemplate.updateMulti(query, update, ReportsMetadata.class);
    }

    @Override
    public Optional<ReportsMetadata> claimNextQueuedJob(int scanLimit, ClaimEligibility eligibility) {
        Query query = new Query(Criteria.where("processingStatus").is(ProcessingStatus.QUEUED));
        query.with(Sort.by(Sort.Direction.ASC, "queuedAt", ReportsConstants.ID));
        query.limit(scanLimit);
        List<ReportsMetadata> candidates = mongoTemplate.find(query, ReportsMetadata.class);
        for (ReportsMetadata candidate : candidates) {
            if (!eligibility.isEligible(candidate)) {
                continue;
            }
            Optional<ReportsMetadata> claimed = claimQueuedById(candidate.getId());
            if (claimed.isPresent()) {
                return claimed;
            }
        }
        return Optional.empty();
    }

    private Optional<ReportsMetadata> claimQueuedById(String metadataId) {
        Query query = new Query(Criteria.where(ReportsConstants.ID).is(metadataId)
                .and("processingStatus").is(ProcessingStatus.QUEUED));
        Update update = new Update()
                .set("processingStatus", ProcessingStatus.IN_PROGRESS)
                .set("fileStatus", FileStatusEnum.IN_PROGRESS)
                .set(ReportsConstants.FIELD_EXECUTION_START_TIME, Instant.now());
        return Optional.ofNullable(mongoTemplate.findAndModify(query, update,
                FindAndModifyOptions.options().returnNew(true), ReportsMetadata.class));
    }

    @Override
    public void requeueInProgressById(String id) {
        Query query = new Query(Criteria.where(ReportsConstants.ID).is(id)
                .and("processingStatus").is(ProcessingStatus.IN_PROGRESS));
        Update update = new Update()
                .set("processingStatus", ProcessingStatus.QUEUED)
                .set("fileStatus", FileStatusEnum.NOT_STARTED)
                .set("queuedAt", Instant.now());
        mongoTemplate.updateFirst(query, update, ReportsMetadata.class);
    }

    @Override
    public boolean existsActiveInProgressByProductAndReportCode(String productName, String reportCode) {
        Query query = new Query(Criteria.where("processingStatus").is(ProcessingStatus.IN_PROGRESS)
                .and(ReportsConstants.FIELD_PRODUCT_NAME).is(productName)
                .and(ReportsConstants.FIELD_REPORT_CODE_SIMPLE).is(reportCode));
        query.limit(1);
        return mongoTemplate.exists(query, ReportsMetadata.class);
    }

    @Override
    public long countInProgressByFormat(ReportFormatEnum format) {
        Query query = new Query(Criteria.where("processingStatus").is(ProcessingStatus.IN_PROGRESS)
                .and(ReportsConstants.FIELD_REPORT_FORMAT).is(format));
        return mongoTemplate.count(query, ReportsMetadata.class);
    }

    @Override
    public List<ReportsMetadata> findRetryCandidates() {
        Criteria criteria = Criteria.where(ReportsConstants.FIELD_RETRYABLE).is(true)
                .and(ReportsConstants.FIELD_RETRY_STATUS).is(RetryStatus.ELIGIBLE);
        List<ReportsMetadata> candidates = reportsMongoTemplate.findAllWithCriteria(ReportsMetadata.class, criteria);
        return candidates.stream()
                .filter(m -> m.getAttemptCount() != null && m.getMaxRetries() != null
                        && m.getAttemptCount() < m.getMaxRetries())
                .toList();
    }

    @Override
    public List<ReportsMetadata> findQueuedBetween(Instant fromInclusive, Instant toExclusive) {
        Criteria criteria = Criteria.where("queuedAt").gte(fromInclusive).lt(toExclusive);
        return reportsMongoTemplate.findAllWithCriteria(ReportsMetadata.class, criteria);
    }
}
