package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.BlockDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

interface SpringDataBlockMongoRepository extends MongoRepository<BlockDocument, String> {
    boolean existsByBlockerProfileIdAndBlockedProfileId(String blockerProfileId, String blockedProfileId);
    List<BlockDocument> findByBlockerProfileId(String blockerProfileId);
    List<BlockDocument> findByBlockerProfileIdOrBlockedProfileId(String profileId, String sameProfileId);
    void deleteByBlockerProfileIdAndBlockedProfileId(String blockerProfileId, String blockedProfileId);
}
