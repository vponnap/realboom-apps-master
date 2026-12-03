package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.repository.document.InterestDocument;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

interface SpringDataInterestMongoRepository extends MongoRepository<InterestDocument, String> {
    Optional<InterestDocument> findBySenderProfileIdAndReceiverProfileId(String senderProfileId, String receiverProfileId);

    List<InterestDocument> findByReceiverProfileId(String receiverProfileId);

    List<InterestDocument> findBySenderProfileId(String senderProfileId);

    List<InterestDocument> findByStatus(DomainEnums.InterestStatus status);

    long countByStatus(DomainEnums.InterestStatus status);

    long countBySenderProfileIdAndCreatedAtAfter(String senderProfileId, Instant since);

    /**
     * Raw filter rather than a derived name: Spring Data Mongo builds one Criteria per
     * property, so a derived "createdAt >= from AND createdAt < to" throws
     * InvalidMongoDbApiUsageException at query time. `Between` would build, but it is
     * inclusive at both ends and would double-count a row sitting exactly on a bucket edge.
     */
    @Query("{ 'createdAt': { $gte: ?0, $lt: ?1 } }")
    List<InterestDocument> findCreatedBetween(Instant from, Instant to);
}
