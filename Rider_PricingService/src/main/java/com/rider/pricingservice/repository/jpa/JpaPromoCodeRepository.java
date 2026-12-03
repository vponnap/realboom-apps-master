package com.rider.pricingservice.repository.jpa;

import com.rider.pricingservice.domain.PromoCodeEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/** Spring Data JPA binding for {@code promo_codes}. Not injected directly — see {@link PromoCodeRepositoryImpl}. */
interface JpaPromoCodeRepository extends JpaRepository<PromoCodeEntity, String> {

    Optional<PromoCodeEntity> findByCodeAndTenantIdAndIsActiveTrue(String code, String tenantId);

    /**
     * The shared (no organization) active promo for a code. Postgres does not enforce uniqueness among shared rows (NULL
     * organizations compare as distinct in the portable V5 index), so this never fails on a manual duplicate: the lowest id wins.
     */
    Optional<PromoCodeEntity> findFirstByCodeAndTenantIdIsNullAndIsActiveTrueOrderByIdAsc(String code);

    List<PromoCodeEntity> findByIsActiveTrueOrderByValidUntilAsc();

    // Atomic increment — avoids lost updates from concurrent redemptions of the same code.
    @Modifying(clearAutomatically = true)
    @Transactional
    @Query("UPDATE PromoCodeEntity p SET p.usedCount = p.usedCount + 1 WHERE p.id = :id AND p.isActive = true")
    void incrementUsedCount(@Param("id") String id);
}
