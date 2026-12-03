package com.rider.onboardingservice.repository.jpa;

import com.rider.onboardingservice.domain.OnboardingSchemaEntity;
import com.rider.onboardingservice.domain.SchemaStatus;
import com.rider.onboardingservice.repository.OnboardingSchemaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** JPA/Postgres adapter for {@link OnboardingSchemaRepository}. */
@Repository
@RequiredArgsConstructor
class OnboardingSchemaRepositoryImpl implements OnboardingSchemaRepository {

    private final JpaOnboardingSchemaRepository jpaRepository;

    @Override
    public OnboardingSchemaEntity save(OnboardingSchemaEntity schema) {
        return jpaRepository.save(schema);
    }

    @Override
    public Optional<OnboardingSchemaEntity> findByTypeCodeAndVersion(String typeCode, int version) {
        return jpaRepository.findByTypeCodeAndVersion(typeCode, version);
    }

    @Override
    public Optional<OnboardingSchemaEntity> findByTypeCodeAndStatus(String typeCode, SchemaStatus status) {
        return jpaRepository.findByTypeCodeAndStatus(typeCode, status);
    }

    @Override
    public List<OnboardingSchemaEntity> findAllByTypeCodeOrderByVersionDesc(String typeCode) {
        return jpaRepository.findAllByTypeCodeOrderByVersionDesc(typeCode);
    }
}
