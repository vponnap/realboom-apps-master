package com.railcab.franchise.domain.referral;

import java.time.LocalDate;
import java.util.Optional;

import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.domain.rule.ScopeFilter;

/** Port to the referral plans of an organization; every call is limited to that organization. */
public interface ReferralPlanStore {

    /**
     * Saves a new plan under the next version of its scope.
     *
     * @throws com.railcab.franchise.domain.FranchiseException (CONFLICT) when its period overlaps another plan of the same scope
     */
    ReferralPlan insert(ReferralPlan plan);

    Optional<ReferralPlan> find(String tenantId, String id);

    /**
     * Replaces a plan if it still has the version the caller saw.
     *
     * @throws com.railcab.franchise.domain.FranchiseException (NOT_FOUND) when there is no such plan, (CONFLICT) when it was changed
     *         meanwhile or the new period overlaps another plan of the scope
     */
    ReferralPlan update(ReferralPlan plan, long expectedVersion);

    Optional<ReferralPlan> findEffective(String tenantId, RuleScope scope, LocalDate day);

    Paging.Result<ReferralPlan> list(String tenantId, ScopeFilter filter, Paging.Query page);
}
