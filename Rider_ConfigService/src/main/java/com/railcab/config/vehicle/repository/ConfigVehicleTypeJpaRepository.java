package com.railcab.config.vehicle.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import com.railcab.config.vehicle.persistence.ConfigVehicleType;

/** Spring Data repository behind {@link VehicleTypeJpaAdapter}. */
public interface ConfigVehicleTypeJpaRepository extends JpaRepository<ConfigVehicleType, Long>, JpaSpecificationExecutor<ConfigVehicleType> {

    Optional<ConfigVehicleType> findByCodeAndTenantId(String code, String tenantId);

    Optional<ConfigVehicleType> findByCodeAndTenantIdIsNull(String code);
}
