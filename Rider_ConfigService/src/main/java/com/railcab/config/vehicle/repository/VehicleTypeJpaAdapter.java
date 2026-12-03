package com.railcab.config.vehicle.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

import com.railcab.config.persistence.TenantSpecifications;
import com.railcab.config.vehicle.persistence.ConfigVehicleType;
import com.railcab.config.vehicle.persistence.ConfigVehicleTypeCity;

/** JPA implementation of {@link VehicleTypeRepository}; active when {@code railcab.config.persistence.type=postgres}. */
@Repository
@ConditionalOnProperty(prefix = "railcab.config.persistence", name = "type", havingValue = "postgres")
public class VehicleTypeJpaAdapter implements VehicleTypeRepository {

    private static final Sort BY_ORDER = Sort.by("sortOrder").ascending().and(Sort.by("code").ascending()).and(Sort.by("id").ascending());

    private final ConfigVehicleTypeJpaRepository types;
    private final ConfigVehicleTypeCityJpaRepository switches;

    public VehicleTypeJpaAdapter(ConfigVehicleTypeJpaRepository types, ConfigVehicleTypeCityJpaRepository switches) {
        this.types = types;
        this.switches = switches;
    }

    @Override
    public ConfigVehicleType save(ConfigVehicleType type) {
        return types.saveAndFlush(type);
    }

    @Override
    public Optional<ConfigVehicleType> findExact(String code, String tenantId) {
        return tenantId == null ? types.findByCodeAndTenantIdIsNull(code) : types.findByCodeAndTenantId(code, tenantId);
    }

    @Override
    public List<ConfigVehicleType> findAll(boolean activeOnly) {
        Specification<ConfigVehicleType> spec = (root, query, cb) -> activeOnly
                ? cb.and(TenantSpecifications.visible(root, cb), cb.isTrue(root.get("active")))
                : TenantSpecifications.visible(root, cb);
        return types.findAll(spec, BY_ORDER);
    }

    @Override
    public Optional<ConfigVehicleTypeCity> findCitySwitch(String vehicleTypeCode, String cityCode, String tenantId) {
        return tenantId == null
                ? switches.findByVehicleTypeCodeAndCityCodeAndTenantIdIsNull(vehicleTypeCode, cityCode)
                : switches.findByVehicleTypeCodeAndCityCodeAndTenantId(vehicleTypeCode, cityCode, tenantId);
    }

    @Override
    public ConfigVehicleTypeCity saveCitySwitch(ConfigVehicleTypeCity cityTypeSwitch) {
        return switches.saveAndFlush(cityTypeSwitch);
    }

    @Override
    public List<ConfigVehicleTypeCity> findCitySwitches(String cityCode) {
        Specification<ConfigVehicleTypeCity> spec = (root, query, cb) -> cb.and(
                TenantSpecifications.visible(root, cb), cb.equal(root.get("cityCode"), cityCode));
        return switches.findAll(spec);
    }

    @Override
    public List<ConfigVehicleTypeCity> findCitySwitchesOfType(String vehicleTypeCode) {
        Specification<ConfigVehicleTypeCity> spec = (root, query, cb) -> cb.and(
                TenantSpecifications.visible(root, cb), cb.equal(root.get("vehicleTypeCode"), vehicleTypeCode));
        return switches.findAll(spec, Sort.by("cityCode").ascending());
    }
}
