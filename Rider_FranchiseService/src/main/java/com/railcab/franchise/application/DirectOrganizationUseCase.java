package com.railcab.franchise.application;

import java.util.Collection;

import com.railcab.franchise.domain.FranchiseModels.FranchiseView;

/**
 * Tells whether an organization now runs its sales itself (operating model DIRECT today) while some of its franchises are still
 * active. Nothing is closed automatically after a switch to DIRECT (owner decision 2026-11-09): the franchise screens use this to
 * tell the administrator to close them.
 */
public interface DirectOrganizationUseCase {

    /**
     * True when at least one of the franchises is ACTIVE and the organization's model today is DIRECT. UAM is not asked when no
     * franchise is active. When UAM cannot answer the result is false (the notice is advice, so a list is never refused for it).
     */
    boolean directWithActiveFranchises(String tenantId, Collection<FranchiseView> franchises);

    /**
     * After a franchise is opened: true (and a warning is logged) when the organization is DIRECT today, so the new franchise would
     * never receive a sale (docs/FRANCHISE_AUDIT.md section 2, cause 3). Advice only: false when UAM cannot answer.
     */
    boolean warnIfOpenedInDirectOrganization(String tenantId, FranchiseView created);
}
