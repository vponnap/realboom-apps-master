package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.repository.document.MutualMatchDocument;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

interface SpringDataMutualMatchMongoRepository extends MongoRepository<MutualMatchDocument, String> {
    Optional<MutualMatchDocument> findByProfileAIdAndProfileBId(String profileAId, String profileBId);

    List<MutualMatchDocument> findByProfileAIdOrProfileBId(String profileAId, String profileBId);

    long countByStatus(DomainEnums.MutualMatchStatus status);

    /**
     * Raw filter rather than a derived name: Spring Data Mongo builds one Criteria per
     * property, so a derived "createdAt >= from AND createdAt < to" throws
     * InvalidMongoDbApiUsageException at query time. `Between` would build, but it is
     * inclusive at both ends and would double-count a row sitting exactly on a bucket edge.
     */
    @Query("{ 'createdAt': { $gte: ?0, $lt: ?1 } }")
    List<MutualMatchDocument> findCreatedBetween(Instant from, Instant to);
}
