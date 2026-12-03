package com.matrimonial.api.repository;

import com.matrimonial.api.domain.ProfileView;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

public interface ProfileViewRepository {
    ProfileView save(ProfileView profileView);
    Optional<ProfileView> findByViewerProfileIdAndViewedProfileId(String viewerProfileId, String viewedProfileId);
    List<ProfileView> findByViewedProfileIdOrderByViewedAtDesc(String viewedProfileId);
    Page<ProfileView> findByViewedProfileId(String viewedProfileId, Pageable pageable);
    long count();

    /** Members whose last look at this profile falls in [from, to): the plan-usage figure (one row per viewer, kept at their latest view). */
    long countViewsOfProfileBetween(String viewedProfileId, java.time.Instant from, java.time.Instant to);
}
