package com.railcab.franchise.adapter.in.web;

import java.util.List;

import com.railcab.franchise.domain.location.LocationRef;
import com.railcab.franchise.domain.plan.ResolutionRule;
import com.railcab.franchise.domain.plan.ResolvedPlan;

/**
 * The plan that applies to a place, as the API shows it.
 *
 * @param rule      OWN, TYPE_DEFAULT, PARENT or GENERAL
 * @param inherited true unless the place has a plan of its own
 * @param source    the place the plan belongs to (or a type default is under); null for country-wide rules and the general plan
 * @param place     the path of the place asked about, top first
 */
public record PlanResolutionResponse(MoneyResponses.FranchisePlanView plan, ResolutionRule rule, boolean inherited, LocationRef source, List<LocationRef> place) {

    public static PlanResolutionResponse of(ResolvedPlan resolved) {
        return new PlanResolutionResponse(MoneyResponses.plan(resolved.plan()), resolved.rule(), resolved.inherited(), resolved.source(), resolved.place());
    }
}
