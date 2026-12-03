package com.railcab.franchise.application;

import java.util.List;
import java.util.Map;

import com.railcab.franchise.domain.named.NamedPlan;
import com.railcab.franchise.domain.named.NamedPlanKind;
import com.railcab.franchise.domain.rule.RuleScope;

/**
 * The catalogue of named plans: fee schedules, commission plans and referral plans an administrator names so that franchise packages
 * can pick them. A named plan's terms are the rules of scope PLAN with its code; this use case keeps the names and checks the picks.
 * The organization always comes from the caller's token.
 */
public interface NamedPlanUseCase {

    /**
     * Makes sure a rule about to be saved under {@code scope} has its named plan: for a PLAN scope the plan is created on first use
     * (with {@code planName}) or renamed when another name is given; every other scope is returned unchanged.
     *
     * @return the scope to save the rule under
     * @throws com.railcab.franchise.domain.FranchiseException (INVALID) for a new plan without a name, an unknown application or a plan
     *         of another application; (CONFLICT) for a name another plan of the kind already has
     */
    RuleScope register(String tenantId, String actorUserId, NamedPlanKind kind, RuleScope scope, String planName);

    /** The named plans of one kind, by name; {@code applicationCode} blank for every application. */
    List<NamedPlan> list(String tenantId, NamedPlanKind kind, String applicationCode);

    /** Code to name of every named plan of one kind, for showing rules and packages. */
    Map<String, String> names(String tenantId, NamedPlanKind kind);

    /**
     * The code of a named plan a package picks, checked: blank gives null (no pick).
     *
     * @throws com.railcab.franchise.domain.FranchiseException (INVALID) for an unknown plan or one of another application
     */
    String requirePick(String tenantId, NamedPlanKind kind, String planCode, String applicationCode);
}
