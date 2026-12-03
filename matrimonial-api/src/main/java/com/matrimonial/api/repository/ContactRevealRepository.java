package com.matrimonial.api.repository;

import com.matrimonial.api.domain.ContactReveal;

import java.util.Optional;

public interface ContactRevealRepository {
    ContactReveal save(ContactReveal reveal);

    /** How many contacts the viewer has revealed since {@code since} (exclusive). */
    long countByViewerProfileIdAndRevealedAtAfter(String viewerProfileId, java.time.Instant since);

    Optional<ContactReveal> findByViewerProfileIdAndViewedProfileId(String viewerProfileId, String viewedProfileId);
}
