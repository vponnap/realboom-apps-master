package com.matrimonial.api.repository;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.ProfileSearchCriteria;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ProfileRepository {
    Profile save(Profile profile);

    Optional<Profile> findById(String id);

    Optional<Profile> findByUserId(String userId);

    boolean existsByUserId(String userId);

    Optional<Profile> findByReferralCode(String referralCode);

    boolean existsByReferralCode(String referralCode);

    Page<Profile> search(ProfileSearchCriteria criteria, Pageable pageable);

    long count();

    long countByReviewStatus(DomainEnums.ReviewStatus reviewStatus);

    /** Analytics: rows created in [from, to) - half-open so adjacent time buckets never double-count. */
    List<Profile> findCreatedBetween(Instant from, Instant to);

    /** Analytics/demographics: every profile in one review state - a full scan, see AnalyticsService. */
    List<Profile> findByReviewStatus(DomainEnums.ReviewStatus reviewStatus);
}
