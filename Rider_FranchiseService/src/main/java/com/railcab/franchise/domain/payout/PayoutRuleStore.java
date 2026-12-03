package com.railcab.franchise.domain.payout;

import java.time.LocalDate;
import java.util.Optional;

import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.domain.rule.ScopeFilter;

/** Port to the payout rules of an organization; every call is limited to that organization. */
public interface PayoutRuleStore {

    /**
     * Saves a new rule under the next version of its scope.
     *
     * @throws com.railcab.franchise.domain.FranchiseException (CONFLICT) when its period overlaps another rule of the same scope
     */
    PayoutRule insert(PayoutRule rule);

    Optional<PayoutRule> find(String tenantId, String id);

    /**
     * Replaces a rule if it still has the version the caller saw.
     *
     * @throws com.railcab.franchise.domain.FranchiseException (NOT_FOUND) when there is no such rule, (CONFLICT) when it was changed
     *         meanwhile or the new period overlaps another rule of the scope
     */
    PayoutRule update(PayoutRule rule, long expectedVersion);

    Optional<PayoutRule> findEffective(String tenantId, RuleScope scope, LocalDate day);

    Paging.Result<PayoutRule> list(String tenantId, ScopeFilter filter, Paging.Query page);
}
