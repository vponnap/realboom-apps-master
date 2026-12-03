package com.rider.pricingservice.service;

import com.railcab.configclient.city.ServiceArea;

/**
 * The city a fare is priced for.
 *
 * @param cityCode    city code (upper case), null when no city is known
 * @param area        the city's service area, null when unknown (no live config, Config down, or no such city)
 * @param serviceable TRUE when the pickup is inside a LIVE city, FALSE when it is outside every city or the city is
 *                    not LIVE, null when it cannot be told (callers must not refuse on null)
 */
public record CityContext(String cityCode, ServiceArea area, Boolean serviceable) {

    /** No city known. */
    public static CityContext none() {
        return new CityContext(null, null, null);
    }

    /** True when the service area is known. */
    public boolean hasArea() {
        return area != null;
    }
}
