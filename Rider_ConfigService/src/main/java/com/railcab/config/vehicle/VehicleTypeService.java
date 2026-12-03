package com.railcab.config.vehicle;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.railcab.config.city.repository.ConfigCityRepository;
import com.railcab.config.common.ConfigException;
import com.railcab.config.security.TenantAccess;
import com.railcab.config.vehicle.dto.VehicleTypeRequests.CitySwitchRequest;
import com.railcab.config.vehicle.dto.VehicleTypeRequests.CitySwitchView;
import com.railcab.config.vehicle.dto.VehicleTypeRequests.CreateVehicleTypeRequest;
import com.railcab.config.vehicle.dto.VehicleTypeRequests.UpdateVehicleTypeRequest;
import com.railcab.config.vehicle.dto.VehicleTypeRequests.VehicleTypeView;
import com.railcab.config.vehicle.model.VehicleCategory;
import com.railcab.config.vehicle.persistence.ConfigVehicleType;
import com.railcab.config.vehicle.persistence.ConfigVehicleTypeCity;
import com.railcab.config.vehicle.repository.VehicleTypeRepository;

/**
 * The vehicle-type catalogue: what can be booked (bike, scooty, auto, cabs) and how many passengers each seats.
 *
 * <p>A type is on or off by default through its {@code active} flag; a city may override that either way with a
 * switch, so a new type can be launched in one city first. Where an organization and the shared set both define a
 * code, the organization's own type (and its own city switches) win. Capacity is a display and validation limit; it
 * does not filter drivers.
 */
@Service
public class VehicleTypeService {

    private final VehicleTypeRepository types;
    private final ConfigCityRepository cities;

    public VehicleTypeService(VehicleTypeRepository types, ConfigCityRepository cities) {
        this.types = types;
        this.cities = cities;
    }

    /**
     * Types visible to the caller. With a {@code cityCode} each row says whether the type is available there
     * ({@code availableInCity}) and {@code availableOnly} then drops the ones that are not; without one,
     * {@code availableOnly} keeps the types that are on by default.
     */
    public List<VehicleTypeView> list(String cityCode, boolean availableOnly) {
        String city = cityCode == null || cityCode.isBlank() ? null : requireCity(cityCode);
        Map<String, ConfigVehicleTypeCity> switches = city == null ? Map.of() : switchesByType(city);
        return ownWins(types.findAll(false)).stream()
                .filter(type -> !availableOnly || available(type, switches.get(type.getCode())))
                .map(type -> view(type, city == null ? null : available(type, switches.get(type.getCode()))))
                .toList();
    }

    public VehicleTypeView get(String code) {
        return view(require(code), null);
    }

    public VehicleTypeView create(CreateVehicleTypeRequest request, String actor) {
        String code = normalizeCode(request.code());
        String tenantId = TenantAccess.stamp();
        if (types.findExact(code, tenantId).isPresent()) {
            throw ConfigException.conflict("Vehicle type " + code + " already exists");
        }
        ConfigVehicleType type = new ConfigVehicleType();
        type.setTenantId(tenantId);
        type.setCode(code);
        type.setName(name(request.name()));
        type.setCategory(category(request.category()));
        type.setPassengerCapacity(capacity(request.passengerCapacity()));
        type.setAirConditioned(Boolean.TRUE.equals(request.airConditioned()));
        type.setIcon(icon(request.icon()));
        type.setSortOrder(request.sortOrder() == null ? 0 : request.sortOrder());
        type.setActive(request.active() == null || request.active());
        type.setCreatedBy(actor);
        type.setUpdatedBy(actor);
        try {
            return view(types.save(type), null);
        } catch (DataIntegrityViolationException e) {
            throw ConfigException.conflict("Vehicle type " + code + " already exists");
        }
    }

    public VehicleTypeView update(String code, UpdateVehicleTypeRequest request, String actor) {
        ConfigVehicleType type = require(code);
        requireWritable(type);
        if (request.name() != null) {
            type.setName(name(request.name()));
        }
        if (request.passengerCapacity() != null) {
            type.setPassengerCapacity(capacity(request.passengerCapacity()));
        }
        if (request.airConditioned() != null) {
            type.setAirConditioned(request.airConditioned());
        }
        if (request.icon() != null) {
            type.setIcon(icon(request.icon()));
        }
        if (request.sortOrder() != null) {
            type.setSortOrder(request.sortOrder());
        }
        if (request.active() != null) {
            type.setActive(request.active());
        }
        type.setUpdatedBy(actor);
        return view(types.save(type), null);
    }

    /** Switches a type off by default; a city with an explicit "on" keeps it. */
    public VehicleTypeView deactivate(String code, String actor) {
        return update(code, new UpdateVehicleTypeRequest(null, null, null, null, null, false), actor);
    }

    /** Explicit switches of one type, by city; a city not listed follows the type's own {@code active} flag. */
    public List<CitySwitchView> citySwitches(String code) {
        require(code);
        Map<String, ConfigVehicleTypeCity> byCity = new LinkedHashMap<>();
        for (ConfigVehicleTypeCity s : types.findCitySwitchesOfType(normalizeCode(code))) {
            byCity.merge(s.getCityCode(), s, (a, b) -> a.getTenantId() != null ? a : b);
        }
        return byCity.values().stream().map(VehicleTypeService::switchView).toList();
    }

    /** Sets a city's switch for a type; the caller's own switch is created or changed, never a shared one. */
    public CitySwitchView setCitySwitch(String code, String cityCode, CitySwitchRequest request, String actor) {
        ConfigVehicleType type = require(code);
        String city = requireCity(cityCode);
        String tenantId = TenantAccess.stamp();
        ConfigVehicleTypeCity row = types.findCitySwitch(type.getCode(), city, tenantId).orElseGet(() -> {
            ConfigVehicleTypeCity created = new ConfigVehicleTypeCity();
            created.setTenantId(tenantId);
            created.setVehicleTypeCode(type.getCode());
            created.setCityCode(city);
            return created;
        });
        row.setEnabled(request.enabled());
        row.setUpdatedBy(actor);
        try {
            return switchView(types.saveCitySwitch(row));
        } catch (DataIntegrityViolationException e) {
            throw ConfigException.conflict("The switch for " + type.getCode() + " in " + city + " was changed at the same time; try again");
        }
    }

    // ---- internals -----------------------------------------------------------------------------

    private ConfigVehicleType require(String code) {
        return types.findByCode(normalizeCode(code))
                .orElseThrow(() -> ConfigException.notFound("Vehicle type " + code + " not found"));
    }

    private String requireCity(String cityCode) {
        String code = cityCode.trim().toUpperCase(Locale.ROOT);
        cities.findByCode(code).orElseThrow(() -> ConfigException.notFound("City " + cityCode + " not found"));
        return code;
    }

    private static void requireWritable(ConfigVehicleType type) {
        if (!TenantAccess.canWrite(type.getTenantId())) {
            throw new ConfigException("This vehicle type is shared or belongs to another scope and cannot be changed here",
                    HttpStatus.FORBIDDEN);
        }
    }

    /** The caller's own switch per type where both exist, else the shared one. */
    private Map<String, ConfigVehicleTypeCity> switchesByType(String city) {
        Map<String, ConfigVehicleTypeCity> byType = new HashMap<>();
        for (ConfigVehicleTypeCity s : types.findCitySwitches(city)) {
            byType.merge(s.getVehicleTypeCode(), s, (a, b) -> a.getTenantId() != null ? a : b);
        }
        return byType;
    }

    private static boolean available(ConfigVehicleType type, ConfigVehicleTypeCity override) {
        return override != null ? override.isEnabled() : type.isActive();
    }

    /** Where an organization and the shared set both define a code, the organization's own type is the one it sees. */
    private static List<ConfigVehicleType> ownWins(List<ConfigVehicleType> rows) {
        Map<String, ConfigVehicleType> byCode = new LinkedHashMap<>();
        for (ConfigVehicleType type : rows) {
            byCode.merge(type.getCode(), type, (a, b) -> a.getTenantId() != null ? a : b);
        }
        return List.copyOf(byCode.values());
    }

    private static String normalizeCode(String code) {
        String normalized = code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
        if (!VehicleTypeConstants.CODE_PATTERN.matcher(normalized).matches()) {
            throw new ConfigException("code must be 2 to 30 upper case letters, digits or underscores, starting with a letter");
        }
        return normalized;
    }

    private static String name(String name) {
        if (!StringUtils.hasText(name)) {
            throw new ConfigException("name cannot be blank");
        }
        return name.trim();
    }

    private static VehicleCategory category(String category) {
        try {
            return VehicleCategory.valueOf(category.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new ConfigException("category must be TWO_WHEELER, THREE_WHEELER or FOUR_WHEELER");
        }
    }

    private static int capacity(Integer capacity) {
        if (capacity == null || capacity < VehicleTypeConstants.MIN_CAPACITY || capacity > VehicleTypeConstants.MAX_CAPACITY) {
            throw new ConfigException("passengerCapacity must be between " + VehicleTypeConstants.MIN_CAPACITY
                    + " and " + VehicleTypeConstants.MAX_CAPACITY);
        }
        return capacity;
    }

    private static String icon(String icon) {
        return StringUtils.hasText(icon) ? icon.trim() : null;
    }

    private static VehicleTypeView view(ConfigVehicleType t, Boolean availableInCity) {
        return new VehicleTypeView(t.getCode(), t.getName(), t.getCategory().name(), t.getPassengerCapacity(),
                t.isAirConditioned(), t.getIcon(), t.getSortOrder(), t.isActive(), availableInCity,
                t.getTenantId() == null, t.getCreatedBy(), t.getUpdatedBy(), t.getCreatedAt(), t.getUpdatedAt());
    }

    private static CitySwitchView switchView(ConfigVehicleTypeCity s) {
        return new CitySwitchView(s.getCityCode(), s.isEnabled(), s.getUpdatedBy(), s.getUpdatedAt());
    }
}
