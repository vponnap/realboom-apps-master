package com.railcab.franchise.application;

import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.location.Location;
import com.railcab.franchise.domain.location.LocationFilter;

/**
 * The shared locations reference: the places (states, districts, cities, ...) franchise plans are set for. Places are platform-wide;
 * the organization of the caller is used only to attribute the audit trail.
 */
public interface LocationUseCase {

    /**
     * What an administrator gives to add or change a place.
     *
     * @param parentId the place above it; null when unknown (or for a state)
     * @param active   null means active on create and unchanged on update
     * @param version  the version read, required on update
     */
    record Command(String countryCode, String type, String code, String name, String parentId, Boolean active, Integer sortOrder, Long version) {
    }

    /** One page of places matching the filter. */
    Paging.Result<Location> search(LocationFilter filter, Paging.Query page);

    /** @throws com.railcab.franchise.domain.FranchiseException (NOT_FOUND) when there is no such place */
    Location get(String id);

    /** The places directly under a place, for a cascading picker; by default only the usable ones (active, under active parents). */
    Paging.Result<Location> children(String parentId, boolean includeInactive, String text, Paging.Query page);

    Location create(String tenantId, String actorUserId, Command command);

    Location update(String tenantId, String actorUserId, String id, Command command);

    /** Activates or deactivates a place; deactivating one that plans use is refused with a conflict. */
    Location setActive(String tenantId, String actorUserId, String id, boolean active, Long version);
}
