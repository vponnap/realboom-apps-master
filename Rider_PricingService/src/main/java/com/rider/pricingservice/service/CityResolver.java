package com.rider.pricingservice.service;

import com.railcab.configclient.city.CityLocator;
import com.railcab.configclient.city.CityLookup;
import com.railcab.configclient.city.ServiceArea;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * Finds the city a fare is priced for: the request's {@code cityCode} when given, otherwise the city that contains the
 * pickup point ({@link CityLocator}, only when live config is on). Never throws: an unknown city prices with the
 * organization's default card and global settings, exactly as before cities existed.
 */
@Component
public class CityResolver {

    private final CityLocator cityLocator;

    @Autowired
    public CityResolver(ObjectProvider<CityLocator> cityLocator) {
        this(cityLocator.getIfAvailable());
    }

    /** Resolver backed by {@code cityLocator} (null = the city comes only from the request). */
    public CityResolver(CityLocator cityLocator) {
        this.cityLocator = cityLocator;
    }

    /**
     * The city for a fare.
     *
     * @param requestedCity city code sent by the caller (may be null or blank)
     * @param pickupLat     pickup latitude (may be null)
     * @param pickupLng     pickup longitude (may be null)
     * @param tenantId      the caller's organization (null = shared cities only)
     */
    public CityContext resolve(String requestedCity, Double pickupLat, Double pickupLng, String tenantId) {
        String requested = normalize(requestedCity);
        if (cityLocator == null) {
            return new CityContext(requested, null, null);
        }
        CityLookup lookup = pickupLat != null && pickupLng != null
                ? cityLocator.locate(pickupLat, pickupLng, tenantId)
                : CityLookup.unknown();
        if (requested == null) {
            return lookup.isFound()
                    ? new CityContext(normalize(lookup.cityCode()), lookup.area(), lookup.area().isLive())
                    : new CityContext(null, null, serviceable(lookup));
        }
        ServiceArea area = lookup.isFound() && requested.equalsIgnoreCase(lookup.cityCode())
                ? lookup.area()
                : cityLocator.byCode(requested, tenantId).orElse(null);
        return new CityContext(requested, area, serviceable(lookup));
    }

    /** Upper-case trimmed city code, or null for null/blank. */
    public static String normalize(String cityCode) {
        return cityCode == null || cityCode.isBlank() ? null : cityCode.trim().toUpperCase(Locale.ROOT);
    }

    private static Boolean serviceable(CityLookup lookup) {
        return switch (lookup.status()) {
            case FOUND -> lookup.area().isLive();
            case OUTSIDE -> Boolean.FALSE;
            case UNKNOWN -> null;
        };
    }
}
