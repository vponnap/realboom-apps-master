package com.railcab.franchise.domain.subscription;

import java.util.Optional;

/** Port: the franchise a driver works for (an ACTIVE franchise member of type DRIVER), if any. */
public interface DriverFranchiseLookup {

    /** @return the driver's franchise in the organization, or empty for a company-run driver */
    Optional<String> franchiseOf(String tenantId, String driverUserId);
}
