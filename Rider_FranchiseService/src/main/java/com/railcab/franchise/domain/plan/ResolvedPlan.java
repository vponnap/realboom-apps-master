package com.railcab.franchise.domain.plan;

import java.util.List;

import com.railcab.franchise.domain.FranchiseModels.FranchisePlan;
import com.railcab.franchise.domain.location.LocationRef;

/**
 * The plan that applies to a place and why.
 *
 * @param rule   which rule matched
 * @param source the place the plan belongs to: the place itself (OWN), the place a type default is under or the parent whose plan
 *               is inherited (null for a country-wide type default, a country plan and the general plan)
 * @param place  the path of the place asked about, top first (empty when none was asked about)
 */
public record ResolvedPlan(FranchisePlan plan, ResolutionRule rule, LocationRef source, List<LocationRef> place) {

    public ResolvedPlan {
        place = place == null ? List.of() : List.copyOf(place);
    }

    /** True when the place has no plan of its own and uses another's. */
    public boolean inherited() {
        return rule != ResolutionRule.OWN;
    }
}
