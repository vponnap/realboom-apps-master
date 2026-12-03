package com.matrimonial.api.repository.jpa;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

interface SpringDataProfileViewJpaRepository extends JpaRepository<ProfileViewEntity, String> {
    Optional<ProfileViewEntity> findByViewerProfileIdAndViewedProfileId(String viewerProfileId, String viewedProfileId);
    List<ProfileViewEntity> findByViewedProfileIdOrderByViewedAtDesc(String viewedProfileId);
    Page<ProfileViewEntity> findByViewedProfileId(String viewedProfileId, Pageable pageable);

    long countByViewedProfileIdAndViewedAtGreaterThanEqualAndViewedAtLessThan(String viewedProfileId, java.time.Instant from, java.time.Instant to);
}
