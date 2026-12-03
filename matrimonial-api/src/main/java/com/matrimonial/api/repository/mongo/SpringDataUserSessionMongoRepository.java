package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.UserSessionDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

interface SpringDataUserSessionMongoRepository extends MongoRepository<UserSessionDocument, String> {
    List<UserSessionDocument> findByUserIdOrderByCreatedAtDesc(String userId);

    Optional<UserSessionDocument> findByRefreshTokenHash(String refreshTokenHash);
}
