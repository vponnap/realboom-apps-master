package com.railcab.config.city;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.railcab.config.city.dto.CityRequests.CityView;
import com.railcab.config.city.dto.CityRequests.CreateCityRequest;
import com.railcab.config.city.dto.CityRequests.ServiceAreaView;
import com.railcab.config.city.dto.CityRequests.UpdateCityRequest;
import com.railcab.config.city.model.CityServiceStatus;
import com.railcab.config.city.persistence.ConfigCity;
import com.railcab.config.city.repository.ConfigCityRepository;
import com.railcab.config.common.ConfigException;
import com.railcab.config.security.TenantAccess;
import com.railcab.config.setting.SettingConstants;
import com.railcab.configclient.city.GeoMath;
import com.railcab.configclient.city.GeoPoint;

/**
 * City master managed through this service. Deactivating a city keeps its overrides; they are not deleted.
 *
 * <p>A city may carry a service area (a drawn boundary, or a circle around its centre). The LIVE, active service
 * areas of one owner (an organization, or the shared set) must not overlap, so a point maps to at most one of its
 * LIVE cities; this is checked on every create and update that leaves the city LIVE with an area.
 */
@Service
public class CityService {

    private final ConfigCityRepository cities;

    public CityService(ConfigCityRepository cities) {
        this.cities = cities;
    }

    public List<CityView> list(boolean activeOnly) {
        return ownWins(cities.findAll(activeOnly)).stream().map(CityService::view).toList();
    }

    public CityView get(String code) {
        return view(require(code));
    }

    public CityView create(CreateCityRequest request, String actor) {
        String code = normalize(request.code());
        String tenantId = TenantAccess.stamp();
        if (cities.findExact(code, tenantId).isPresent()) {
            throw ConfigException.conflict("City " + code + " already exists");
        }
        ConfigCity city = new ConfigCity();
        city.setTenantId(tenantId);
        city.setCode(code);
        city.setName(request.name().trim());
        city.setTimezone(zone(request.timezone()));
        city.setTier(CityAreaValidator.tier(request.tier()));
        CityAreaValidator.requireCenterPair(request.centerLat(), request.centerLng());
        if (request.centerLat() != null) {
            city.setCenterLat(CityAreaValidator.latitude(request.centerLat(), "centerLat"));
            city.setCenterLng(CityAreaValidator.longitude(request.centerLng(), "centerLng"));
        }
        if (request.serviceRadiusKm() != null) {
            city.setServiceRadiusKm(CityAreaValidator.radius(request.serviceRadiusKm()));
        }
        city.setBoundary(CityBoundaryJson.write(CityAreaValidator.boundary(request.boundary())));
        if (request.serviceStatus() != null) {
            city.setServiceStatus(CityAreaValidator.serviceStatus(request.serviceStatus()));
        }
        city.setLocationId(CityAreaValidator.locationId(request.locationId()));
        city.setCreatedBy(actor);
        city.setUpdatedBy(actor);
        checkArea(city);
        try {
            return view(cities.save(city));
        } catch (DataIntegrityViolationException e) {
            throw ConfigException.conflict("City " + code + " already exists");
        }
    }

    public CityView update(String code, UpdateCityRequest request, String actor) {
        ConfigCity city = require(code);
        if (!TenantAccess.canWrite(city.getTenantId())) {
            throw new ConfigException("This city is shared or belongs to another scope and cannot be changed here",
                    HttpStatus.FORBIDDEN);
        }
        if (request.name() != null) {
            if (request.name().isBlank()) {
                throw new ConfigException("name cannot be blank");
            }
            city.setName(request.name().trim());
        }
        if (request.timezone() != null) {
            city.setTimezone(zone(request.timezone()));
        }
        if (request.active() != null) {
            city.setActive(request.active());
        }
        applyArea(city, request);
        city.setUpdatedBy(actor);
        checkArea(city);
        return view(cities.save(city));
    }

    public CityView deactivate(String code, String actor) {
        return update(code, new UpdateCityRequest(null, null, false), actor);
    }

    /**
     * Active cities with a service area visible to the caller's organization (own plus shared; the organization's
     * own city wins where both use a code). Served to other services through {@code /internal/cities/service-areas}.
     */
    public List<ServiceAreaView> serviceAreas() {
        return activeAreasFor(TenantAccess.stamp()).stream().map(CityService::serviceAreaView).toList();
    }

    /** Active cities with a usable area visible to {@code tenantId} (own wins over shared per code), by code. */
    List<ConfigCity> activeAreasFor(String tenantId) {
        return ownWins(cities.findActiveVisibleTo(tenantId)).stream().filter(CityGeometry::hasArea).toList();
    }

    // ---- internals -----------------------------------------------------------------------------

    /** Where an organization and the shared set both define a code, the organization's own city is the one it sees. */
    private static List<ConfigCity> ownWins(List<ConfigCity> rows) {
        Map<String, ConfigCity> byCode = new LinkedHashMap<>();
        for (ConfigCity city : rows) {
            byCode.merge(city.getCode(), city, (a, b) -> a.getTenantId() != null ? a : b);
        }
        return List.copyOf(byCode.values());
    }

    private static void applyArea(ConfigCity city, UpdateCityRequest request) {
        if (request.tier() != null) {
            city.setTier(CityAreaValidator.tier(request.tier()));
        }
        CityAreaValidator.requireCenterPair(request.centerLat(), request.centerLng());
        if (request.centerLat() != null) {
            city.setCenterLat(CityAreaValidator.latitude(request.centerLat(), "centerLat"));
            city.setCenterLng(CityAreaValidator.longitude(request.centerLng(), "centerLng"));
        }
        if (request.serviceRadiusKm() != null) {
            city.setServiceRadiusKm(CityAreaValidator.radius(request.serviceRadiusKm()));
        }
        if (request.boundary() != null) {
            city.setBoundary(CityBoundaryJson.write(CityAreaValidator.boundary(request.boundary())));
        }
        if (request.serviceStatus() != null) {
            city.setServiceStatus(CityAreaValidator.serviceStatus(request.serviceStatus()));
        }
        if (request.locationId() != null) {
            city.setLocationId(CityAreaValidator.locationId(request.locationId()));
        }
    }

    /** Cross-field rules on the city as it will be stored: a radius needs a centre; LIVE areas must not overlap. */
    private void checkArea(ConfigCity city) {
        if (city.getServiceRadiusKm() != null && city.getCenterLat() == null) {
            throw new ConfigException("serviceRadiusKm needs centerLat and centerLng");
        }
        if (!CityGeometry.isLive(city) || !CityGeometry.hasArea(city)) {
            return;
        }
        List<GeoPoint> mine = CityGeometry.polygon(city);
        for (ConfigCity other : cities.findAllOwnedBy(city.getTenantId())) {
            // codes are unique per owner, so the same code is this city itself
            if (other.getCode().equals(city.getCode()) || !CityGeometry.isLive(other) || !CityGeometry.hasArea(other)) {
                continue;
            }
            if (GeoMath.polygonsOverlap(mine, CityGeometry.polygon(other))) {
                throw ConfigException.conflict("The service area of city " + city.getCode()
                        + " overlaps the LIVE city " + other.getCode() + "; change one of the areas or pause one city");
            }
        }
    }

    private ConfigCity require(String code) {
        return cities.findByCode(normalize(code)).orElseThrow(() -> ConfigException.notFound("Unknown city " + code));
    }

    private static String normalize(String code) {
        String c = code == null ? "" : code.trim().toUpperCase();
        if (!SettingConstants.CITY_CODE.matcher(c).matches()) {
            throw new ConfigException("City code must be 2 to 20 letters, digits, - or _");
        }
        return c;
    }

    private static String zone(String timezone) {
        try {
            return ZoneId.of(timezone.trim()).getId();
        } catch (DateTimeException e) {
            throw new ConfigException("Unknown timezone " + timezone);
        }
    }

    private static String status(CityServiceStatus s) {
        return s == null ? CityServiceStatus.LIVE.name() : s.name();
    }

    private static CityView view(ConfigCity c) {
        return new CityView(c.getCode(), c.getName(), c.getTimezone(), c.isActive(),
                c.getTier() == null ? null : c.getTier().name(), status(c.getServiceStatus()),
                c.getCenterLat(), c.getCenterLng(), c.getServiceRadiusKm(),
                CityBoundaryJson.read(c.getBoundary()), c.getLocationId(), c.getCreatedBy(), c.getUpdatedBy(),
                c.getCreatedAt(), c.getUpdatedAt());
    }

    private static ServiceAreaView serviceAreaView(ConfigCity c) {
        return new ServiceAreaView(c.getCode(), c.getName(), c.getTier() == null ? null : c.getTier().name(),
                c.getTimezone(), status(c.getServiceStatus()), c.getCenterLat(), c.getCenterLng(),
                c.getServiceRadiusKm(), CityBoundaryJson.read(c.getBoundary()), c.getTenantId(), c.getLocationId());
    }
}
