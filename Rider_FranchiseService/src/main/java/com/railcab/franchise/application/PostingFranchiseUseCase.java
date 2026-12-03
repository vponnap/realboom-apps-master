package com.railcab.franchise.application;

/**
 * Which franchise a sale is shared under (docs/DRIVER_FRANCHISE_SUBSCRIPTION_PLAN.md, D9): when the provider of the sale (the driver) is
 * an active DRIVER member of a franchise of the organization for the sale's application, that franchise, whose commission plan applies
 * and whose owner is the OWNER; otherwise the franchise the caller named (the pickup point's operator, or none for a company-run sale).
 */
public interface PostingFranchiseUseCase {

    /**
     * @param requestedFranchiseId the franchise the caller named (null or blank: none)
     * @param providerUserId       the provider of the sale (null or blank: none, the requested franchise stays)
     * @return the franchise id to share the sale under, or null for a company-run sale
     */
    String franchiseOf(String tenantId, String vertical, String requestedFranchiseId, String providerUserId);
}
