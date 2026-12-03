package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.EmailOtpDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

interface SpringDataEmailOtpMongoRepository extends MongoRepository<EmailOtpDocument, String> {
    Optional<EmailOtpDocument> findByUserId(String userId);
}
