package com.rider.locationservice.location.service;

import com.railcab.configclient.city.CityLocator;
import com.railcab.configclient.city.CityLookup;
import com.rider.locationservice.config.LocationSettings;
import com.rider.locationservice.security.TenantAccess;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * The radius of the customer's "cars near you" search ({@code GET /api/v1/location/drivers/nearby}) when the caller
 * gives none: {@code geo.nearbyDisplayRadiusKm} for the operating city at the point, looked up with
 * {@link CityLocator} for the caller's organization (so one organization's city is never used for another). A point
 * in no city, or a lookup that cannot answer, reads the organization/global value. Without live config (no locator)
 * nothing changes: the search keeps its existing default radius.
 */
@Service
public class NearbyDisplayRadiusService {

    private final CityLocator cityLocator;
    private final LocationSettings settings;

    @Autowired
    public NearbyDisplayRadiusService(ObjectProvider<CityLocator> cityLocator, LocationSettings settings) {
        this(cityLocator.getIfAvailable(), settings);
    }

    /**
     * @param cityLocator the city lookup, or null when live config is off
     * @param settings    the location settings
     */
    public NearbyDisplayRadiusService(CityLocator cityLocator, LocationSettings settings) {
        this.cityLocator = cityLocator;
        this.settings = settings;
    }

    /**
     * @param requestedKm the radius the caller asked for, used as-is when present
     * @return the radius to search, or null to let the search use its own default (no locator)
     */
    public Double radiusKm(double lat, double lng, Double requestedKm) {
        if (requestedKm != null || cityLocator == null) {
            return requestedKm;
        }
        String tenantId = TenantAccess.stamp();
        CityLookup lookup = cityLocator.locate(lat, lng, tenantId);
        return settings.nearbyDisplayRadiusKm(lookup.cityCode(), tenantId);
    }
}
