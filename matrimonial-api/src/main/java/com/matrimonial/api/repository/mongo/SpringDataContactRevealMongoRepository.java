package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.ContactRevealDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

interface SpringDataContactRevealMongoRepository extends MongoRepository<ContactRevealDocument, String> {
    long countByViewerProfileIdAndRevealedAtAfter(String viewerProfileId, java.time.Instant since);

    Optional<ContactRevealDocument> findByViewerProfileIdAndViewedProfileId(String viewerProfileId, String viewedProfileId);
}
