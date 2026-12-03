package com.railcab.franchise.application;

import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.commission.CashbackCondition;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.CommissionPlan;
import com.railcab.franchise.domain.commission.CommissionPlan.PlanLine;
import com.railcab.franchise.domain.commission.CommissionPlanStore;
import com.railcab.franchise.domain.fee.GstTreatment;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.domain.rule.ScopeFilter;

/**
 * Commission plans: how a payment is shared, per scope and period. A new rate is a new plan (next version of the scope); a plan in
 * force can only be closed. Ledger entries keep the plan id and version they were computed with.
 */
public interface CommissionPlanUseCase {

    /**
     * @param scope           where it applies (ignored when changing a plan: a plan never moves to another scope)
     * @param gstTreatment    NOT_APPLICABLE when null
     * @param gstRateBp       the default GST rate setting when GST applies and this is null
     * @param roundingMode    the default rounding setting when null
     * @param remainderParty  OWNER when null
     * @param cashbackCondition ALWAYS when null
     * @param unearnedCashbackParty the default setting when null
     * @param agentMinBp      the default bounds apply when the plan has a percentage AGENT line and both bounds are null
     * @param version         the plan version the caller saw; required when changing a plan
     */
    record Command(RuleScope scope, LocalDate effectiveFrom, LocalDate effectiveTo, GstTreatment gstTreatment, Integer gstRateBp,
                   RoundingMode roundingMode, CommissionParty remainderParty, CashbackCondition cashbackCondition,
                   CommissionParty unearnedCashbackParty, Integer agentMinBp, Integer agentMaxBp, List<PlanLine> lines, Long version) {
    }

    /** @throws com.railcab.franchise.domain.FranchiseException (INVALID) for lines that do not add up, (CONFLICT) for an overlapping period */
    CommissionPlanStore.Stored create(String tenantId, String actorUserId, Command command);

    /**
     * @throws com.railcab.franchise.domain.FranchiseException (NOT_FOUND) for an unknown plan, (CONFLICT) for a stale version, an overlap, or a
     *         change to a plan in force other than its end date
     */
    CommissionPlanStore.Stored update(String tenantId, String actorUserId, String id, Command command);

    CommissionPlanStore.Stored get(String tenantId, String id);

    Paging.Result<CommissionPlanStore.Stored> list(String tenantId, ScopeFilter filter, Paging.Query page);
}
