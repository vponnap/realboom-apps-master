package com.railcab.franchise.adapter.in.web;

import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

import com.railcab.franchise.domain.commission.CashbackCondition;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.CommissionPlan;
import com.railcab.franchise.domain.fee.GstTreatment;
import com.railcab.franchise.domain.rule.RuleScope;

/**
 * A commission plan as the API returns it. {@code planVersion} is the version of the plan within its scope (1, 2, ...) that ledger
 * entries record; {@code version} is the row's lock counter, which a caller sends back when changing the plan (null when the plan
 * was resolved rather than read). The lines' amounts are {@code {code, value}} in the deployment currency, as plans keep them.
 */
public record CommissionPlanResponse(String id, RuleScope scope, int planVersion, LocalDate effectiveFrom, LocalDate effectiveTo, Integer gstRateBp,
                                     GstTreatment gstTreatment, RoundingMode roundingMode, CommissionParty remainderParty,
                                     CashbackCondition cashbackCondition, CommissionParty unearnedCashbackParty, Integer agentMinBp,
                                     Integer agentMaxBp, List<MoneyResponses.PlanLineView> lines, Long version) {

    static CommissionPlanResponse of(CommissionPlan p, Long lockVersion) {
        return new CommissionPlanResponse(p.id(), p.scope(), p.version(), p.effectiveFrom(), p.effectiveTo(), p.gstRateBp(), p.gstTreatment(),
                p.roundingMode(), p.remainderParty(), p.cashbackCondition(), p.unearnedCashbackParty(), p.agentMinBp(), p.agentMaxBp(), MoneyResponses.lines(p.lines(), null),
                lockVersion);
    }
}
