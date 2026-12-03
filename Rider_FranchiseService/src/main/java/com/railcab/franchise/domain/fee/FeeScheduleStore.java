package com.railcab.franchise.domain.fee;

import java.time.LocalDate;
import java.util.Optional;

import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.domain.rule.ScopeFilter;

/** Port to the fee schedule of an organization; every call is limited to that organization. */
public interface FeeScheduleStore {

    /**
     * Saves a new row and gives it the next schedule version of its scope.
     *
     * @throws com.railcab.franchise.domain.FranchiseException (CONFLICT) when its period overlaps another row of the same scope
     */
    FeeSchedule insert(FeeSchedule schedule);

    Optional<FeeSchedule> find(String tenantId, String id);

    /**
     * Replaces a row if it still has the version the caller saw.
     *
     * @throws com.railcab.franchise.domain.FranchiseException (NOT_FOUND) when there is no such row, (CONFLICT) when it was changed
     *         meanwhile or the new period overlaps another row of the scope
     */
    FeeSchedule update(FeeSchedule schedule, long expectedVersion);

    /** The row of exactly this scope in force that day. */
    Optional<FeeSchedule> findEffective(String tenantId, RuleScope scope, LocalDate day);

    Paging.Result<FeeSchedule> list(String tenantId, ScopeFilter filter, Paging.Query page);
}
