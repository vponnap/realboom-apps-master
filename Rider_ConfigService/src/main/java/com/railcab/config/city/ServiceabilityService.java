package com.railcab.config.city;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.railcab.config.city.dto.CityRequests.EffectiveSettingView;
import com.railcab.config.city.dto.CityRequests.ServiceabilityView;
import com.railcab.config.city.persistence.ConfigCity;
import com.railcab.config.common.ConfigException;
import com.railcab.config.security.TenantAccess;
import com.railcab.config.setting.SettingResolver;
import com.railcab.config.setting.SettingResolver.ResolvedValue;

/**
 * Answers "what applies at this map point" for the admin Serviceability check: the city whose service area contains
 * the point (the caller's own city wins over a shared one, then a LIVE one), whether bookings are taken there, and
 * the effective city-dependent settings with their source. Read-only; same matching as the services'
 * {@code CityLocator}.
 */
@Service
public class ServiceabilityService {

    private final CityService cities;
    private final SettingResolver resolver;

    public ServiceabilityService(CityService cities, SettingResolver resolver) {
        this.cities = cities;
        this.resolver = resolver;
    }

    /**
     * @param lat latitude, -90..90
     * @param lng longitude, -180..180
     * @throws ConfigException 400 when a coordinate is missing or out of range
     */
    public ServiceabilityView check(BigDecimal lat, BigDecimal lng) {
        if (lat == null || lng == null) {
            throw new ConfigException("lat and lng are required");
        }
        CityAreaValidator.latitude(lat, "lat");
        CityAreaValidator.longitude(lng, "lng");
        String tenantId = TenantAccess.stamp();
        double pLat = lat.doubleValue();
        double pLng = lng.doubleValue();
        Optional<ConfigCity> found = cities.activeAreasFor(tenantId).stream()
                .filter(c -> CityGeometry.toServiceArea(c).contains(pLat, pLng))
                .min(CityGeometry.preference(tenantId));
        String cityCode = found.map(ConfigCity::getCode).orElse(null);
        Map<String, EffectiveSettingView> settings = new LinkedHashMap<>();
        Map<String, ResolvedValue> values = resolver.resolve(cityCode, CityAreaConstants.SERVICEABILITY_SETTING_KEYS).values();
        for (String key : CityAreaConstants.SERVICEABILITY_SETTING_KEYS) {
            ResolvedValue v = values.get(key);
            if (v != null) {
                settings.put(key, new EffectiveSettingView(v.value(), v.source().name()));
            }
        }
        if (found.isEmpty()) {
            return new ServiceabilityView(false, null, null, null, null, null, settings);
        }
        ConfigCity c = found.get();
        return new ServiceabilityView(CityGeometry.isLive(c), c.getCode(), c.getName(),
                c.getTier() == null ? null : c.getTier().name(), c.getServiceStatus().name(), c.getTimezone(), settings);
    }
}
