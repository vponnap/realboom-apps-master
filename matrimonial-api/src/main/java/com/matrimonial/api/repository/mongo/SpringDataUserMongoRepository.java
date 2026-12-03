package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.repository.document.UserDocument;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

interface SpringDataUserMongoRepository extends MongoRepository<UserDocument, String> {
    Optional<UserDocument> findByEmail(String email);

    List<UserDocument> findByPhoneNumber(String phoneNumber);

    Optional<UserDocument> findByGoogleId(String googleId);

    boolean existsByEmail(String email);

    boolean existsByRolesContaining(DomainEnums.Role role);

    List<UserDocument> findByRolesContaining(DomainEnums.Role role);

    long countByAccountStatus(DomainEnums.AccountStatus accountStatus);

    List<UserDocument> findByTenantIdIsNull(org.springframework.data.domain.Pageable pageable);

    List<UserDocument> findByAccountStatus(DomainEnums.AccountStatus accountStatus);

    /**
     * Raw filter rather than a derived name: Spring Data Mongo builds one Criteria per
     * property, so a derived "createdAt >= from AND createdAt < to" throws
     * InvalidMongoDbApiUsageException at query time. `Between` would build, but it is
     * inclusive at both ends and would double-count a row sitting exactly on a bucket edge.
     */
    @Query("{ 'createdAt': { $gte: ?0, $lt: ?1 } }")
    List<UserDocument> findCreatedBetween(Instant from, Instant to);
}
