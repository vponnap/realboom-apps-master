package com.railcab.franchise.domain.plan;

import com.railcab.franchise.domain.location.LocationLevel;
import com.railcab.franchise.domain.location.LocationType;

/**
 * What a plan list is narrowed by; every field is optional.
 *
 * @param locationType the type of the plan's place (PLACE plans) or the type a type default covers
 * @param level        the level of that type
 * @param stateId      plans whose place is this state or lies under it (a type default under it counts)
 * @param districtId   plans whose place is this district or lies under it
 * @param text         part of the place name, state, district, city, country or application, any case
 */
public record PlanFilter(String applicationCode, PlanScope scope, LocationType locationType, LocationLevel level, String stateId,
                         String districtId, String text) {

    public static PlanFilter none() {
        return new PlanFilter(null, null, null, null, null, null, null);
    }

    /** True when nothing narrows the list. */
    public boolean isEmpty() {
        return applicationCode == null && scope == null && locationType == null && level == null && stateId == null
                && districtId == null && text == null;
    }
}
