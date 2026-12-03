package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.repository.document.ProfileDocument;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.Optional;import java.time.Instant;
import java.util.List;

interface SpringDataProfileMongoRepository extends MongoRepository<ProfileDocument, String> {
    Optional<ProfileDocument> findByUserId(String userId);

    boolean existsByUserId(String userId);

    Optional<ProfileDocument> findByReferralCode(String referralCode);

    boolean existsByReferralCode(String referralCode);

    long countByReviewStatus(DomainEnums.ReviewStatus reviewStatus);

    /**
     * Raw filter rather than a derived name: Spring Data Mongo builds one Criteria per
     * property, so a derived "createdAt >= from AND createdAt < to" throws
     * InvalidMongoDbApiUsageException at query time. `Between` would build, but it is
     * inclusive at both ends and would double-count a row sitting exactly on a bucket edge.
     */
    @Query("{ 'createdAt': { $gte: ?0, $lt: ?1 } }")
    List<ProfileDocument> findCreatedBetween(Instant from, Instant to);

    List<ProfileDocument> findByReviewStatus(DomainEnums.ReviewStatus reviewStatus);
}
