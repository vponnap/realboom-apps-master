package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.ProfileBoostDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

interface SpringDataProfileBoostMongoRepository extends MongoRepository<ProfileBoostDocument, String> {
    Optional<ProfileBoostDocument> findByProfileId(String profileId);

    List<ProfileBoostDocument> findByProfileIdIn(Collection<String> profileIds);
}
