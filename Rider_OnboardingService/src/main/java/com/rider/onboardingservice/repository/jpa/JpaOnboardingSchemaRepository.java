package com.rider.onboardingservice.repository.jpa;

import com.rider.onboardingservice.domain.OnboardingSchemaEntity;
import com.rider.onboardingservice.domain.SchemaStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/** Spring Data JPA binding for {@code onboarding_schemas}. Not injected directly — see {@link OnboardingSchemaRepositoryImpl}. */
interface JpaOnboardingSchemaRepository extends JpaRepository<OnboardingSchemaEntity, String> {

    Optional<OnboardingSchemaEntity> findByTypeCodeAndVersion(String typeCode, int version);

    Optional<OnboardingSchemaEntity> findByTypeCodeAndStatus(String typeCode, SchemaStatus status);

    List<OnboardingSchemaEntity> findAllByTypeCodeOrderByVersionDesc(String typeCode);
}
