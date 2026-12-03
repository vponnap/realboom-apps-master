package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.FranchiseBiodataDocument;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

interface SpringDataFranchiseBiodataMongoRepository extends MongoRepository<FranchiseBiodataDocument, String> {
    Optional<FranchiseBiodataDocument> findByProfileId(String profileId);
}
