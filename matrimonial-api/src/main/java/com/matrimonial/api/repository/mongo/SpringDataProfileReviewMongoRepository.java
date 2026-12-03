package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.ProfileReviewDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

interface SpringDataProfileReviewMongoRepository extends MongoRepository<ProfileReviewDocument, String> {
    List<ProfileReviewDocument> findByProfileIdOrderByCreatedAtDesc(String profileId);
}
