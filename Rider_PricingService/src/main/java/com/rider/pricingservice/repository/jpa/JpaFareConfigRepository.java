package com.rider.pricingservice.repository.jpa;

import com.rider.pricingservice.domain.FareConfigEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/** Spring Data JPA binding for {@code fare_configs}. Not injected directly — see {@link FareConfigRepositoryImpl}. */
interface JpaFareConfigRepository extends JpaRepository<FareConfigEntity, String> {

    Optional<FareConfigEntity> findFirstByActiveTrueAndTenantIdAndCityCodeIsNullOrderByEffectiveFromDesc(String tenantId);

    Optional<FareConfigEntity> findFirstByActiveTrueAndTenantIdIsNullAndCityCodeIsNullOrderByEffectiveFromDesc();

    Optional<FareConfigEntity> findFirstByActiveTrueAndTenantIdAndCityCodeOrderByEffectiveFromDesc(String tenantId, String cityCode);

    Optional<FareConfigEntity> findFirstByActiveTrueAndTenantIdIsNullAndCityCodeOrderByEffectiveFromDesc(String cityCode);

    List<FareConfigEntity> findAllByOrderByEffectiveFromDesc();
}
