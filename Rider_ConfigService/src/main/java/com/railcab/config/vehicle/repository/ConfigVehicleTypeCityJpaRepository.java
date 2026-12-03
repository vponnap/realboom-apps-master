package com.railcab.config.vehicle.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import com.railcab.config.vehicle.persistence.ConfigVehicleTypeCity;

/** Spring Data repository behind {@link VehicleTypeJpaAdapter}. */
public interface ConfigVehicleTypeCityJpaRepository extends JpaRepository<ConfigVehicleTypeCity, Long>, JpaSpecificationExecutor<ConfigVehicleTypeCity> {

    Optional<ConfigVehicleTypeCity> findByVehicleTypeCodeAndCityCodeAndTenantId(String vehicleTypeCode, String cityCode, String tenantId);

    Optional<ConfigVehicleTypeCity> findByVehicleTypeCodeAndCityCodeAndTenantIdIsNull(String vehicleTypeCode, String cityCode);
}
