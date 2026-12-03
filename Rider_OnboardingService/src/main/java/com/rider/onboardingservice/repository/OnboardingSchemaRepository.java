package com.rider.onboardingservice.repository;

import com.rider.onboardingservice.domain.OnboardingSchemaEntity;
import com.rider.onboardingservice.domain.SchemaStatus;

import java.util.List;
import java.util.Optional;

/** Persistence port for {@code onboarding_schemas}. See OnboardingTypeRepository's javadoc for the pattern. */
public interface OnboardingSchemaRepository {

    OnboardingSchemaEntity save(OnboardingSchemaEntity schema);

    Optional<OnboardingSchemaEntity> findByTypeCodeAndVersion(String typeCode, int version);

    Optional<OnboardingSchemaEntity> findByTypeCodeAndStatus(String typeCode, SchemaStatus status);

    List<OnboardingSchemaEntity> findAllByTypeCodeOrderByVersionDesc(String typeCode);
}
