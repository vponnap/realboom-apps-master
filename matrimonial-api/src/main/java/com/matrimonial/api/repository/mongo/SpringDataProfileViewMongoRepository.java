package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.ProfileViewDocument;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

interface SpringDataProfileViewMongoRepository extends MongoRepository<ProfileViewDocument, String> {
    Optional<ProfileViewDocument> findByViewerProfileIdAndViewedProfileId(String viewerProfileId, String viewedProfileId);
    List<ProfileViewDocument> findByViewedProfileIdOrderByViewedAtDesc(String viewedProfileId);
    Page<ProfileViewDocument> findByViewedProfileId(String viewedProfileId, Pageable pageable);

    long countByViewedProfileIdAndViewedAtGreaterThanEqualAndViewedAtLessThan(String viewedProfileId, java.time.Instant from, java.time.Instant to);
}
