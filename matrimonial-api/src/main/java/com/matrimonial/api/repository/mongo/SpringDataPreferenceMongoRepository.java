package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.PreferenceDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

interface SpringDataPreferenceMongoRepository extends MongoRepository<PreferenceDocument, String> {
    Optional<PreferenceDocument> findByProfileId(String profileId);
}
