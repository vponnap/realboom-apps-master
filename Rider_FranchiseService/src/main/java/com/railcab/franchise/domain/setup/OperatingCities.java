package com.railcab.franchise.domain.setup;

import java.util.List;

/**
 * Port to the organization's operating cities (owned by Rider_ConfigService) and the place each one is linked to. Read only; Config
 * does not call this service, so this makes no call cycle.
 */
public interface OperatingCities {

    /** A city and its place link ({@code locationId} null when not linked). */
    record CityLink(String code, String name, String locationId) {
    }

    /** Every city visible to the organization (its own and shared ones); empty when the list cannot be read right now. */
    List<CityLink> cities(String tenantId);
}
