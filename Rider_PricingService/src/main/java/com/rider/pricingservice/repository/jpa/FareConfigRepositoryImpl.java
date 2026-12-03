package com.rider.pricingservice.repository.jpa;

import com.rider.pricingservice.domain.FareConfigEntity;
import com.rider.pricingservice.repository.FareConfigRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** JPA/Postgres adapter for {@link FareConfigRepository}. */
@Repository
@RequiredArgsConstructor
class FareConfigRepositoryImpl implements FareConfigRepository {

    private final JpaFareConfigRepository jpaRepository;

    @Override
    public FareConfigEntity save(FareConfigEntity fareConfig) {
        return jpaRepository.save(fareConfig);
    }

    @Override
    public Optional<FareConfigEntity> findById(String id) {
        return jpaRepository.findById(id);
    }

    @Override
    public List<FareConfigEntity> findAll() {
        return jpaRepository.findAll();
    }

    @Override
    public Optional<FareConfigEntity> findActiveByTenant(String tenantId) {
        return tenantId == null
                ? jpaRepository.findFirstByActiveTrueAndTenantIdIsNullAndCityCodeIsNullOrderByEffectiveFromDesc()
                : jpaRepository.findFirstByActiveTrueAndTenantIdAndCityCodeIsNullOrderByEffectiveFromDesc(tenantId);
    }

    @Override
    public Optional<FareConfigEntity> findActiveByTenantAndCity(String tenantId, String cityCode) {
        if (cityCode == null) {
            return findActiveByTenant(tenantId);
        }
        return tenantId == null
                ? jpaRepository.findFirstByActiveTrueAndTenantIdIsNullAndCityCodeOrderByEffectiveFromDesc(cityCode)
                : jpaRepository.findFirstByActiveTrueAndTenantIdAndCityCodeOrderByEffectiveFromDesc(tenantId, cityCode);
    }

    @Override
    public List<FareConfigEntity> findAllByOrderByEffectiveFromDesc() {
        return jpaRepository.findAllByOrderByEffectiveFromDesc();
    }
}
