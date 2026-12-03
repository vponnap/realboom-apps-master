package com.railcab.franchise.application;

import java.util.List;
import java.util.Optional;

import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.driver.AddedDriver;
import com.railcab.franchise.domain.driver.DriverFranchise;
import com.railcab.franchise.domain.driver.DriverFranchiseOption;
import com.railcab.franchise.domain.driver.DriverMember;

/**
 * Drivers and the franchise they ride for (docs/DRIVER_FRANCHISE_SUBSCRIPTION_PLAN.md, D1–D2): the franchises a driver can pick,
 * the driver's membership and the drivers of a franchise. A driver never takes an agent place. Every call is for one organization.
 */
public interface DriverMembershipUseCase {

    /** A franchise that can take drivers: ACTIVE, with the driver application. A franchise has no name of its own: {@code name} is its code. */
    record DriverFranchiseRef(String franchiseId, String code, String name, String ownerUserId) {
    }

    /** A driver joining a franchise; {@code phone} and {@code email} are optional. */
    record AddDriverCommand(String userId, String franchiseId, String name, String phone, String email) {
    }

    /** The ACTIVE franchises of the organization that take drivers, each with its city, sorted by city name then code. */
    List<DriverFranchiseOption> franchiseOptions(String tenantId);

    /** The franchise when it is an ACTIVE franchise of the organization with the driver application; empty otherwise. */
    Optional<DriverFranchiseRef> driverFranchise(String tenantId, String franchiseId);

    /**
     * Makes the driver an ACTIVE member of the franchise. Idempotent: a repeat answers the existing membership with
     * {@code created = false}. Never uses an agent place.
     *
     * @throws com.railcab.franchise.domain.FranchiseException INVALID for a missing organization, driver, franchise or name or a
     *         franchise without the driver application; NOT_FOUND when the organization has no such ACTIVE franchise; CONFLICT when
     *         the driver rides for another franchise of the organization
     */
    AddedDriver addDriver(String tenantId, AddDriverCommand command);

    /**
     * An administrator links an existing driver (for example one approved before franchises existed) to a franchise of the
     * organization: {@link #addDriver} with the driver's name defaulting to the user id when none is given.
     *
     * @throws com.railcab.franchise.domain.FranchiseException as {@link #addDriver}
     */
    AddedDriver linkDriverAsAdmin(String tenantId, String actorUserId, AddDriverCommand command);

    /**
     * An administrator ends the driver's ACTIVE membership of a franchise of the organization (whatever the franchise's status), so
     * the driver becomes company-run and can be linked to another franchise.
     *
     * @throws com.railcab.franchise.domain.FranchiseException NOT_FOUND when the organization has no such franchise or the driver is
     *         not an ACTIVE driver of it
     */
    void unlinkDriverAsAdmin(String tenantId, String actorUserId, String franchiseId, String userId);

    /** The ACTIVE franchise the driver rides for; empty for a company-run driver. */
    Optional<DriverFranchise> franchiseOfDriver(String tenantId, String userId);

    /**
     * The drivers of a franchise the caller owns, by name.
     *
     * @throws com.railcab.franchise.domain.FranchiseException (NOT_FOUND) when the franchise does not exist, is not active or is not the caller's
     */
    Paging.Result<DriverMember> driversOfOwnFranchise(String tenantId, String callerUserId, String franchiseId, Paging.Query page);

    /**
     * The same list for an administrator, for any franchise of the organization whatever its status; who may call it is decided by
     * the gateway's privilege.
     *
     * @throws com.railcab.franchise.domain.FranchiseException (NOT_FOUND) when the organization has no such franchise
     */
    Paging.Result<DriverMember> driversAsAdmin(String tenantId, String franchiseId, Paging.Query page);
}
