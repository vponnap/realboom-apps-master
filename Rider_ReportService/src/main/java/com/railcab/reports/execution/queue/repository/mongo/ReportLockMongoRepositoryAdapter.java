package com.railcab.reports.execution.queue.repository.mongo;

import java.time.Duration;
import java.time.Instant;

import org.bson.Document;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.execution.queue.repository.ReportLockRepository;

/** MongoDB adapter: a lock is a document whose {@code _id} is the key, so a second insert fails on the unique id. */
@Repository
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "mongo", matchIfMissing = true)
public class ReportLockMongoRepositoryAdapter implements ReportLockRepository {

    private final MongoTemplate mongoTemplate;

    public ReportLockMongoRepositoryAdapter(@Qualifier("mongoTemplate") MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public boolean tryAcquire(String key, Duration ttl) {
        Instant now = Instant.now();
        // An expired lease no longer blocks (the original relied on nothing removing it; a crashed holder blocked forever).
        mongoTemplate.remove(Query.query(Criteria.where("_id").is(key).and("expiresAt").lte(now)),
                ReportsConstants.C017_REPORT_LOCKS);
        try {
            mongoTemplate.insert(new Document("_id", key).append("createdAt", now).append("expiresAt", now.plus(ttl)),
                    ReportsConstants.C017_REPORT_LOCKS);
            return true;
        } catch (DuplicateKeyException e) {
            return false;
        }
    }

    @Override
    public void release(String key) {
        mongoTemplate.remove(Query.query(Criteria.where("_id").is(key)), ReportsConstants.C017_REPORT_LOCKS);
    }
}
