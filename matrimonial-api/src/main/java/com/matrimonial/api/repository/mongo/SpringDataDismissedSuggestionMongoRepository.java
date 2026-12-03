package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.DismissedSuggestionDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

interface SpringDataDismissedSuggestionMongoRepository extends MongoRepository<DismissedSuggestionDocument, String> {
    boolean existsByProfileIdAndDismissedProfileId(String profileId, String dismissedProfileId);

    List<DismissedSuggestionDocument> findByProfileId(String profileId);

    void deleteByProfileIdAndDismissedProfileId(String profileId, String dismissedProfileId);
}
