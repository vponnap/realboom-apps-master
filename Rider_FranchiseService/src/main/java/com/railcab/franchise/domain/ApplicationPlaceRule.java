package com.railcab.franchise.domain;

/**
 * Whether an application is sold by place (decision D2, docs/FRANCHISE_PLAN.md): a franchise for a location-based application must
 * cover a place, since sales are routed to franchises by place. Backed by the event-type catalog's {@code location_based} flag;
 * the constant {@link FranchiseConstants#LOCATION_BASED_APPLICATIONS} answers for an application the catalog has no row for.
 */
public interface ApplicationPlaceRule {

    /** True when a franchise for the application must name a place. A blank or unknown code is not location-based. */
    boolean isLocationBased(String applicationCode);
}
