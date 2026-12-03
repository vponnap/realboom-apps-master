package com.railcab.reports.generation.manual.queue.repository.mongo;

import java.time.Instant;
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

import com.railcab.reports.constants.EnumHelper.MerchantSelectionType;
import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.generation.manual.queue.MerchantReportBatch;
import com.railcab.reports.generation.manual.queue.repository.MerchantReportBatchRepository;

@Repository
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "mongo", matchIfMissing = true)
public class MerchantReportBatchMongoRepositoryAdapter implements MerchantReportBatchRepository {

    private final MongoTemplate mongoTemplate;

    public MerchantReportBatchMongoRepositoryAdapter(@Qualifier("mongoTemplate") MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public MerchantReportBatch insert(MerchantReportBatch batch) {
        mongoTemplate.insert(batch);
        return batch;
    }

    @Override
    public Optional<MerchantReportBatch> findById(String id) {
        return Optional.ofNullable(mongoTemplate.findById(id, MerchantReportBatch.class));
    }

    @Override
    public Optional<MerchantReportBatch> claimNextQueuedAllBatch() {
        Query query = new Query(Criteria.where("status").is(ProcessingStatus.QUEUED)
                .and("selectionType").is(MerchantSelectionType.ALL.name()));
        query.with(Sort.by(Sort.Direction.ASC, "createdAt", ReportsConstants.ID));
        Update update = new Update()
                .set("status", ProcessingStatus.IN_PROGRESS)
                .set("buildStartedAt", Instant.now());
        return Optional.ofNullable(mongoTemplate.findAndModify(query, update,
                FindAndModifyOptions.options().returnNew(true), MerchantReportBatch.class));
    }

    @Override
    public void updateBatchProgress(String batchId, String buildCursorMerchantId, Integer totalMerchants,
            Integer queuedMerchants, ProcessingStatus status, Instant buildCompletedAt, Instant expiresAt) {
        Query query = new Query(Criteria.where(ReportsConstants.ID).is(batchId));
        Update update = new Update();
        if (buildCursorMerchantId != null) {
            update.set("buildCursorMerchantId", buildCursorMerchantId);
        }
        if (totalMerchants != null) {
            update.set("totalMerchants", totalMerchants);
        }
        if (queuedMerchants != null) {
            update.set("queuedMerchants", queuedMerchants);
        }
        if (status != null) {
            update.set("status", status);
        }
        if (buildCompletedAt != null) {
            update.set("buildCompletedAt", buildCompletedAt);
        }
        if (expiresAt != null) {
            update.set("expiresAt", expiresAt);
        }
        mongoTemplate.updateFirst(query, update, MerchantReportBatch.class);
    }

    @Override
    public boolean existsByIdAndStatus(String id, ProcessingStatus status) {
        Query query = new Query(Criteria.where(ReportsConstants.ID).is(id).and("status").is(status));
        return mongoTemplate.exists(query, MerchantReportBatch.class);
    }

    @Override
    public void updateExpiresAtIfStatus(String batchId, ProcessingStatus status, Instant expiresAt) {
        Query query = new Query(Criteria.where(ReportsConstants.ID).is(batchId).and("status").is(status));
        Update update = new Update();
        if (expiresAt == null) {
            update.unset("expiresAt");
        } else {
            update.set("expiresAt", expiresAt);
        }
        mongoTemplate.updateFirst(query, update, MerchantReportBatch.class);
    }

    @Override
    public long deleteByStatusAndBuildCompletedAtBefore(ProcessingStatus status, Instant cutoff) {
        Query query = new Query(Criteria.where("status").is(status).and("buildCompletedAt").lt(cutoff));
        return mongoTemplate.remove(query, MerchantReportBatch.class).getDeletedCount();
    }
}
