package com.railcab.franchise.domain.commission;

import java.time.LocalDate;
import java.util.Optional;

import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.domain.rule.ScopeFilter;

/** Port to the commission plans of an organization; every call is limited to that organization. */
public interface CommissionPlanStore {

    /** A stored plan with the optimistic-lock counter the caller sends back when changing it. */
    record Stored(CommissionPlan plan, long version) {
    }

    /**
     * Saves a plan with its lines exactly as given (its version is the caller's).
     *
     * @throws com.railcab.franchise.domain.FranchiseException (CONFLICT) when the scope already has this version
     */
    void save(CommissionPlan plan);

    /**
     * Saves a new plan under the next version of its scope.
     *
     * @return the plan as stored (with the version it was given)
     * @throws com.railcab.franchise.domain.FranchiseException (CONFLICT) when its period overlaps another plan of the same scope
     */
    CommissionPlan insertNextVersion(CommissionPlan plan);

    /** The plan of the vertical-wide scope that applies on the day (the highest version when several do). */
    default Optional<CommissionPlan> findEffective(String tenantId, String vertical, LocalDate day) {
        return findEffective(tenantId, RuleScope.ofVertical(vertical), day);
    }

    /** The plan of exactly this scope that applies on the day (the highest version when several do). */
    Optional<CommissionPlan> findEffective(String tenantId, RuleScope scope, LocalDate day);

    Optional<Stored> find(String tenantId, String id);

    /**
     * Replaces a plan and its lines if it still has the version the caller saw.
     *
     * @throws com.railcab.franchise.domain.FranchiseException (NOT_FOUND) when there is no such plan, (CONFLICT) when it was changed
     *         meanwhile or the new period overlaps another plan of the scope
     */
    Stored update(CommissionPlan plan, long expectedVersion);

    Paging.Result<Stored> list(String tenantId, ScopeFilter filter, Paging.Query page);

    /** True when the organization has a plan (any version, in force or not) of exactly this scope, event type included. */
    boolean exists(String tenantId, RuleScope scope);
}
