package com.railcab.franchise.domain.driver;

import java.util.List;
import java.util.Optional;

import com.railcab.franchise.domain.Paging;

/**
 * Port to the drivers of franchises ({@code franchise_member} rows of type DRIVER, application BESTRIDE_RIDER_APP). Every call is
 * limited to one organization. Drivers never use an agent place and are never listed as agents.
 */
public interface DriverMembershipStore {

    /**
     * Records the driver as an ACTIVE member of the franchise. Idempotent: when the driver is already ACTIVE in this franchise the
     * existing membership is answered with {@code created = false}. The franchise is not checked here (the caller has checked it).
     *
     * @throws com.railcab.franchise.domain.FranchiseException (CONFLICT) when the driver is ACTIVE in another franchise of the organization
     */
    AddedDriver addDriver(String tenantId, NewDriver driver);

    /**
     * Ends the driver's ACTIVE membership of the franchise (status REMOVED; the row stays as history and never blocks a new link).
     *
     * @return false when the driver has no ACTIVE membership of that franchise in the organization
     */
    boolean removeDriver(String tenantId, String franchiseId, String userId);

    /** The ACTIVE franchise the driver is an ACTIVE member of, if any (empty for a company-run driver). */
    Optional<DriverFranchise> activeFranchiseOfDriver(String tenantId, String userId);

    /** The ACTIVE drivers of the franchise, by name; one page. */
    Paging.Result<DriverMember> drivers(String tenantId, String franchiseId, Paging.Query page);

    /**
     * The ACTIVE franchises of the organization that have {@code applicationCode}, each with its city, sorted by city name (a
     * franchise without a place last) then code; at most {@code limit}.
     */
    List<DriverFranchiseOption> franchiseOptions(String tenantId, String applicationCode, int limit);
}
