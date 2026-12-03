package com.rider.onboardingservice.repository.jpa;

import com.rider.onboardingservice.domain.OnboardingTypeEntity;
import com.rider.onboardingservice.repository.OnboardingTypeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** JPA/Postgres adapter for {@link OnboardingTypeRepository}. */
@Repository
@RequiredArgsConstructor
class OnboardingTypeRepositoryImpl implements OnboardingTypeRepository {

    private final JpaOnboardingTypeRepository jpaRepository;

    @Override
    public OnboardingTypeEntity save(OnboardingTypeEntity type) {
        return jpaRepository.save(type);
    }

    @Override
    public Optional<OnboardingTypeEntity> findByCode(String code) {
        return jpaRepository.findByCode(code);
    }

    @Override
    public List<OnboardingTypeEntity> findAll() {
        return jpaRepository.findAll();
    }

    @Override
    public boolean existsByCode(String code) {
        return jpaRepository.existsByCode(code);
    }
}
