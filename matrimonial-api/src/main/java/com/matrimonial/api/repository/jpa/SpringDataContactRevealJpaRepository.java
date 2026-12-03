package com.matrimonial.api.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

interface SpringDataContactRevealJpaRepository extends JpaRepository<ContactRevealEntity, String> {
    long countByViewerProfileIdAndRevealedAtAfter(String viewerProfileId, java.time.Instant since);

    Optional<ContactRevealEntity> findByViewerProfileIdAndViewedProfileId(String viewerProfileId, String viewedProfileId);
}
