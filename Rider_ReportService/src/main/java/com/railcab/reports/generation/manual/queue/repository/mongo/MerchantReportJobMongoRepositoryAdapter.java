package com.railcab.reports.generation.manual.queue.repository.mongo;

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

import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.generation.manual.queue.MerchantReportJob;
import com.railcab.reports.generation.manual.queue.repository.MerchantReportJobRepository;

@Repository
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "mongo", matchIfMissing = true)
public class MerchantReportJobMongoRepositoryAdapter implements MerchantReportJobRepository {

    private final MongoTemplate mongoTemplate;

    public MerchantReportJobMongoRepositoryAdapter(@Qualifier("mongoTemplate") MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public void insertAll(List<MerchantReportJob> jobs) {
        if (jobs == null || jobs.isEmpty()) {
            return;
        }
        mongoTemplate.insert(jobs, MerchantReportJob.class);
    }

    @Override
    public Optional<MerchantReportJob> claimNextQueuedJob() {
        Query query = new Query(Criteria.where("status").is(ProcessingStatus.QUEUED));
        query.with(Sort.by(Sort.Direction.ASC, "queuedAt", ReportsConstants.ID));
        Instant now = Instant.now();
        Update update = new Update()
                .set("status", ProcessingStatus.IN_PROGRESS)
                .set("startedAt", now)
                .inc("attemptCount", 1)
                .unset("completedAt")
                .unset("totalExecutionDurationMs")
                .unset("failureReason")
                .unset("expiresAt");
        return Optional.ofNullable(mongoTemplate.findAndModify(query, update,
                FindAndModifyOptions.options().returnNew(true), MerchantReportJob.class));
    }

    @Override
    public void markCompleted(String jobId, Instant completedAt, long durationMs, Instant expiresAt) {
        Query query = new Query(Criteria.where(ReportsConstants.ID).is(jobId));
        Update update = new Update()
                .set("status", ProcessingStatus.SUCCESS)
                .set("completedAt", completedAt)
                .set("totalExecutionDurationMs", durationMs)
                .unset("failureReason");
        setOrUnsetExpiry(update, expiresAt);
        mongoTemplate.updateFirst(query, update, MerchantReportJob.class);
    }

    @Override
    public void markFailed(String jobId, Instant completedAt, long durationMs, String failureReason, Instant expiresAt) {
        Query query = new Query(Criteria.where(ReportsConstants.ID).is(jobId));
        Update update = new Update()
                .set("status", ProcessingStatus.FAILED)
                .set("completedAt", completedAt)
                .set("totalExecutionDurationMs", durationMs)
                .set("failureReason", failureReason);
        setOrUnsetExpiry(update, expiresAt);
        mongoTemplate.updateFirst(query, update, MerchantReportJob.class);
    }

    @Override
    public void requeue(String jobId) {
        Query query = new Query(Criteria.where(ReportsConstants.ID).is(jobId));
        Update update = new Update()
                .set("status", ProcessingStatus.QUEUED)
                .set("queuedAt", Instant.now())
                .unset("startedAt")
                .unset("completedAt")
                .unset("totalExecutionDurationMs")
                .unset("failureReason")
                .unset("expiresAt");
        mongoTemplate.updateFirst(query, update, MerchantReportJob.class);
    }

    @Override
    public void requeueStaleInProgressJobs(Instant staleBefore) {
        Query query = new Query(Criteria.where("status").is(ProcessingStatus.IN_PROGRESS)
                .and("startedAt").lt(staleBefore));
        Update update = new Update()
                .set("status", ProcessingStatus.QUEUED)
                .set("queuedAt", Instant.now())
                .unset("startedAt")
                .unset("completedAt")
                .unset("totalExecutionDurationMs")
                .unset("failureReason")
                .unset("expiresAt");
        mongoTemplate.updateMulti(query, update, MerchantReportJob.class);
    }

    @Override
    public boolean existsActiveByBatchId(String batchId) {
        Query query = new Query(Criteria.where("batchId").is(batchId)
                .and("status").in(ProcessingStatus.QUEUED, ProcessingStatus.IN_PROGRESS));
        return mongoTemplate.exists(query, MerchantReportJob.class);
    }

    @Override
    public boolean existsFailedByBatchId(String batchId) {
        Query query = new Query(Criteria.where("batchId").is(batchId).and("status").is(ProcessingStatus.FAILED));
        return mongoTemplate.exists(query, MerchantReportJob.class);
    }

    @Override
    public long deleteByStatusAndCompletedAtBefore(ProcessingStatus status, Instant cutoff) {
        Query query = new Query(Criteria.where("status").is(status).and("completedAt").lt(cutoff));
        return mongoTemplate.remove(query, MerchantReportJob.class).getDeletedCount();
    }

    private void setOrUnsetExpiry(Update update, Instant expiresAt) {
        if (expiresAt == null) {
            update.unset("expiresAt");
        } else {
            update.set("expiresAt", expiresAt);
        }
    }
}
