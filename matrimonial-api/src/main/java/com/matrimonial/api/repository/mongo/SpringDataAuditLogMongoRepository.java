package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.AuditLogDocument;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;import java.time.Instant;

import java.util.List;

interface SpringDataAuditLogMongoRepository extends MongoRepository<AuditLogDocument, String> {
    // findAll(Pageable) and count() are inherited - no custom query needed.

    /**
     * Raw filter rather than a derived name: Spring Data Mongo builds one Criteria per
     * property, so a derived "createdAt >= from AND createdAt < to" throws
     * InvalidMongoDbApiUsageException at query time. `Between` would build, but it is
     * inclusive at both ends and would double-count a row sitting exactly on a bucket edge.
     */
    @Query("{ 'createdAt': { $gte: ?0, $lt: ?1 } }")
    List<AuditLogDocument> findCreatedBetween(Instant from, Instant to);
}
