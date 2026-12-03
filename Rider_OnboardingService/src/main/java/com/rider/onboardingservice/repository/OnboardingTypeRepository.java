package com.rider.onboardingservice.repository;

import com.rider.onboardingservice.domain.OnboardingTypeEntity;

import java.util.List;
import java.util.Optional;

/**
 * Persistence port for {@code onboarding_types} — database-agnostic by design, mirroring
 * Rider_PricingService's FareConfigRepository pattern. Implementations (e.g.
 * {@code jpa.OnboardingTypeRepositoryImpl}) own the storage-specific details.
 */
public interface OnboardingTypeRepository {

    OnboardingTypeEntity save(OnboardingTypeEntity type);

    Optional<OnboardingTypeEntity> findByCode(String code);

    List<OnboardingTypeEntity> findAll();

    boolean existsByCode(String code);
}
