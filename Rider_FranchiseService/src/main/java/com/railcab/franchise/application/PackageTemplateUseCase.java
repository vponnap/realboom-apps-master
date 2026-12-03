package com.railcab.franchise.application;


import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.packages.PackageTemplate;
import com.railcab.franchise.domain.packages.PackageTemplateStore;

/**
 * Franchise package templates: per application, the named plans a franchise follows (a fee plan, a commission plan and a referral
 * plan, each optional). The agent places come from the fee plan. A franchise opened from a package is linked to those plans. The
 * organization always comes from the caller's token.
 */
public interface PackageTemplateUseCase {

    /**
     * @param placeType           the type of place the package is for (a LocationType name); blank for any place. A franchise opened from it
     *                            must cover a place of this type
     * @param feePlanCode        the named fee plan it follows (it also sets the agent places); blank for the fee schedule that applies
     * @param commissionPlanCode  the named commission plan it follows; blank for the commission plan that applies
     * @param referralPlanCode    the named referral plan it follows; blank for the referral plan that applies
     * @param active              null keeps a template's state (a new one starts active)
     * @param version             the version the caller saw; required when changing a template
     */
    record Command(String name, String applicationCode, String description, String placeType, String feePlanCode,
                   String commissionPlanCode, String referralPlanCode, Boolean active, Long version) {

        /** A command for a package that is for any place. */
        public Command(String name, String applicationCode, String description, String feePlanCode, String commissionPlanCode,
                       String referralPlanCode, Boolean active, Long version) {
            this(name, applicationCode, description, null, feePlanCode, commissionPlanCode, referralPlanCode, active, version);
        }
    }

    /** @throws com.railcab.franchise.domain.FranchiseException (INVALID) for an unknown application or plan, or a plan of another application; (CONFLICT) for a taken name */
    PackageTemplate create(String tenantId, String actorUserId, Command command);

    /** @throws com.railcab.franchise.domain.FranchiseException (NOT_FOUND) for an unknown template, (CONFLICT) for a stale version or a taken name */
    PackageTemplate update(String tenantId, String actorUserId, String id, Command command);

    PackageTemplate get(String tenantId, String id);

    Paging.Result<PackageTemplate> list(String tenantId, PackageTemplateStore.Filter filter, Paging.Query page);
}
