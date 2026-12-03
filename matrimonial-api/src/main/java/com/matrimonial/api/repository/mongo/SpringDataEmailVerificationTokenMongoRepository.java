package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.EmailVerificationTokenDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

interface SpringDataEmailVerificationTokenMongoRepository
        extends MongoRepository<EmailVerificationTokenDocument, String> {
    Optional<EmailVerificationTokenDocument> findByToken(String token);
}
