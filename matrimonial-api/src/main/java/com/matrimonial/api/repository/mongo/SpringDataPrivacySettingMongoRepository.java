package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.PrivacySettingDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

interface SpringDataPrivacySettingMongoRepository extends MongoRepository<PrivacySettingDocument, String> {
    Optional<PrivacySettingDocument> findByProfileId(String profileId);
}
