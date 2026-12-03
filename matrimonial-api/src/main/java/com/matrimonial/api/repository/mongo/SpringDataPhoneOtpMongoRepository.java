package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.PhoneOtpDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

interface SpringDataPhoneOtpMongoRepository extends MongoRepository<PhoneOtpDocument, String> {
    Optional<PhoneOtpDocument> findByUserId(String userId);
}
