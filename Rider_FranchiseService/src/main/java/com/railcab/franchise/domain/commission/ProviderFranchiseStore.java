package com.railcab.franchise.domain.commission;

import java.util.Optional;

/**
 * Port to the franchise a provider (a driver) belongs to (docs/DRIVER_FRANCHISE_SUBSCRIPTION_PLAN.md, D1 and D9): the active
 * {@code DRIVER} membership of the user in one organization. Every call is limited to that organization.
 */
public interface ProviderFranchiseStore {

    /**
     * The id of the active franchise whose active DRIVER member {@code userId} is for {@code applicationCode} in the organization, or
     * empty when the user is no such member (a company-run driver, or someone who is not a driver).
     */
    Optional<String> activeDriverFranchise(String tenantId, String userId, String applicationCode);
}
