package com.rider.onboardingservice.repository.jpa;

import com.rider.onboardingservice.domain.OnboardingTypeEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/** Spring Data JPA binding for {@code onboarding_types}. Not injected directly — see {@link OnboardingTypeRepositoryImpl}. */
interface JpaOnboardingTypeRepository extends JpaRepository<OnboardingTypeEntity, String> {

    Optional<OnboardingTypeEntity> findByCode(String code);

    boolean existsByCode(String code);
}
