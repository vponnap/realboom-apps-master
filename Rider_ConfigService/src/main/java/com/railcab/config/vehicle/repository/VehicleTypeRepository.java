package com.railcab.config.vehicle.repository;

import java.util.List;
import java.util.Optional;

import com.railcab.config.security.TenantAccess;
import com.railcab.config.vehicle.persistence.ConfigVehicleType;
import com.railcab.config.vehicle.persistence.ConfigVehicleTypeCity;

/**
 * Persistence port for the vehicle-type catalogue and the per-city switches. A row belongs to one organization
 * ({@code tenantId}) or, when that is null, is shared by every organization.
 */
public interface VehicleTypeRepository {

    ConfigVehicleType save(ConfigVehicleType type);

    /** The type with this code owned by exactly this organization ({@code tenantId} null = the shared type). */
    Optional<ConfigVehicleType> findExact(String code, String tenantId);

    /** The type an organization uses for a code: its own, otherwise the shared one (never another organization's). */
    default Optional<ConfigVehicleType> findByCodeFor(String code, String tenantId) {
        if (tenantId != null) {
            Optional<ConfigVehicleType> own = findExact(code, tenantId);
            if (own.isPresent()) {
                return own;
            }
        }
        return findExact(code, null);
    }

    /** The type for the current caller's organization. */
    default Optional<ConfigVehicleType> findByCode(String code) {
        return findByCodeFor(code, TenantAccess.stamp());
    }

    /** Types the current caller may read (own plus shared, so a code can appear twice), by sort order then code. */
    List<ConfigVehicleType> findAll(boolean activeOnly);

    /** The city switch with exactly this owner, type and city. */
    Optional<ConfigVehicleTypeCity> findCitySwitch(String vehicleTypeCode, String cityCode, String tenantId);

    ConfigVehicleTypeCity saveCitySwitch(ConfigVehicleTypeCity cityTypeSwitch);

    /** City switches the current caller may read (own plus shared) for one city. */
    List<ConfigVehicleTypeCity> findCitySwitches(String cityCode);

    /** City switches the current caller may read (own plus shared) for one vehicle type, by city code. */
    List<ConfigVehicleTypeCity> findCitySwitchesOfType(String vehicleTypeCode);
}
