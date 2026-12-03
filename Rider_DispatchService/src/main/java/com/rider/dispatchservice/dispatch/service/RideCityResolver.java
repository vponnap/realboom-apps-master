package com.rider.dispatchservice.dispatch.service;

import com.railcab.configclient.city.CityLocator;
import com.railcab.configclient.city.CityLookup;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * Decides the operating city of a ride being dispatched: the city code the ride carries (from Rider_RideService), else
 * the city Config's service areas put the pickup point in ({@link CityLocator}). The locator exists only with live
 * config on; without it, or when the point is in no city or Config cannot answer, the ride has no city and the
 * organization/global settings apply. Never throws, so the city can never stop a dispatch.
 */
@Component
@Slf4j
public class RideCityResolver {

    private final CityLocator cityLocator;

    @Autowired
    public RideCityResolver(ObjectProvider<CityLocator> cityLocator) {
        this(cityLocator.getIfAvailable());
    }

    /** @param cityLocator the locator, null when live config is off */
    public RideCityResolver(CityLocator cityLocator) {
        this.cityLocator = cityLocator;
    }

    /**
     * @param cityCode  the city the ride carries, null or blank for none
     * @param pickupLat pickup latitude, null when unknown
     * @param pickupLng pickup longitude, null when unknown
     * @param tenantId  the ride's organization (passed explicitly: the consumer thread has no request organization)
     * @return the city code, upper case, or null when the ride is in no known city
     */
    public String resolve(String cityCode, Double pickupLat, Double pickupLng, String tenantId) {
        String carried = normalize(cityCode);
        if (carried != null) {
            return carried;
        }
        if (cityLocator == null || pickupLat == null || pickupLng == null) {
            return null;
        }
        CityLookup lookup = cityLocator.locate(pickupLat, pickupLng, tenantId);
        if (lookup == null || lookup.status() != CityLookup.Status.FOUND) {
            return null;
        }
        return normalize(lookup.cityCode());
    }

    /** Trimmed, upper-case code; null when blank or longer than the stored column allows. */
    static String normalize(String cityCode) {
        if (cityCode == null || cityCode.isBlank()) {
            return null;
        }
        String code = cityCode.trim().toUpperCase(Locale.ROOT);
        if (code.length() > DispatchConstants.CITY_CODE_MAX_LENGTH) {
            log.warn("Ignoring a ride city code longer than {} characters", DispatchConstants.CITY_CODE_MAX_LENGTH);
            return null;
        }
        return code;
    }
}
