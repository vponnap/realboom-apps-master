package com.railcab.franchise.application;

import java.time.LocalDate;

import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.fee.FeeSchedule;
import com.railcab.franchise.domain.fee.FeeTermsDraft;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.domain.rule.ScopeFilter;

/** The franchise fee schedule: what a franchise costs, per scope and period. A new fee is a new row; a fee in force can only be closed. */
public interface FeeScheduleUseCase {

    /**
     * @param scope         where it applies (ignored when changing a row: a row never moves to another scope)
     * @param currency      ISO code; the franchise currency setting when blank
     * @param maxAgents     most agents; the agent cap setting when null
     * @param version       the row version the caller saw; required when changing a row
     */
    record Command(RuleScope scope, FeeTermsDraft terms, String currency, Integer maxAgents, Integer maxMembers, LocalDate effectiveFrom,
                   LocalDate effectiveTo, Long version) {
    }

    /** @throws com.railcab.franchise.domain.FranchiseException (CONFLICT) when the period overlaps another row of the scope */
    FeeSchedule create(String tenantId, String actorUserId, Command command);

    /**
     * @throws com.railcab.franchise.domain.FranchiseException (NOT_FOUND) for an unknown row, (CONFLICT) for a stale version, an overlap, or a
     *         change to a row in force other than its end date
     */
    FeeSchedule update(String tenantId, String actorUserId, String id, Command command);

    /** One row of the organization, so a form can be reopened by its id. @throws com.railcab.franchise.domain.FranchiseException (NOT_FOUND) when there is none */
    FeeSchedule get(String tenantId, String id);

    Paging.Result<FeeSchedule> list(String tenantId, ScopeFilter filter, Paging.Query page);
}
