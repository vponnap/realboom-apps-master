package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.DomainEnums;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;import java.time.Instant;
import java.util.List;

interface SpringDataProfileJpaRepository extends JpaRepository<ProfileEntity, String>,
        JpaSpecificationExecutor<ProfileEntity> {
    Optional<ProfileEntity> findByUserId(String userId);

    boolean existsByUserId(String userId);

    Optional<ProfileEntity> findByReferralCode(String referralCode);

    boolean existsByReferralCode(String referralCode);

    long countByReviewStatus(DomainEnums.ReviewStatus reviewStatus);

    List<ProfileEntity> findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(Instant from, Instant to);

    List<ProfileEntity> findByReviewStatus(DomainEnums.ReviewStatus reviewStatus);
}
