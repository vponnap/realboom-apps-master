package com.railcab.franchise.application;

import com.railcab.franchise.domain.FranchiseModels.FranchisePlan;
import com.railcab.franchise.domain.FranchiseModels.FranchisePlans;
import com.railcab.franchise.domain.FranchiseModels.PlanCommand;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.plan.PlanFilter;
import com.railcab.franchise.domain.plan.ResolvedPlan;

/**
 * Franchise plans: the agent places and fee suggested when a franchise is opened for an application. A plan is set for one place
 * (one own plan per place per application), as a type default ("all towns under district X"), for a country, or as the
 * application's general plan. The organization always comes from the caller's token; places are shared across organizations.
 */
public interface FranchisePlanUseCase {

    /** Every plan of the organization, with the currency used when a plan names none (the first release's unpaged list). */
    FranchisePlans plans(String tenantId);

    /** The current plan in the caller's organization, including its place path; 404 when absent. */
    FranchisePlan get(String tenantId, String planId);

    /** One page of the organization's plans matching the filter. */
    FranchisePlans search(String tenantId, PlanFilter filter, Paging.Query page);

    FranchisePlan create(String tenantId, String actorUserId, PlanCommand command);

    FranchisePlan update(String tenantId, String actorUserId, String planId, PlanCommand command);

    void delete(String tenantId, String actorUserId, String planId);

    /**
     * The plan that applies to a place for an application: its own, a type default, the nearest parent's, the country's, or the
     * general plan, with the rule that matched. Without a place, only the general plan can match.
     *
     * @throws com.railcab.franchise.domain.FranchiseException NOT_FOUND when no plan applies or the place is unknown, INVALID when the
     *         place is not active
     */
    ResolvedPlan resolve(String tenantId, String applicationCode, String locationId);
}
