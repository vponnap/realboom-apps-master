package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.RmAssignmentDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

interface SpringDataRmAssignmentMongoRepository extends MongoRepository<RmAssignmentDocument, String> {
    Optional<RmAssignmentDocument> findByProfileId(String profileId);

    List<RmAssignmentDocument> findByOpsUserId(String opsUserId);
}
