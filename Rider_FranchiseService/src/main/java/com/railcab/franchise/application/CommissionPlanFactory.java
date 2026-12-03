package com.railcab.franchise.application;

import java.util.Comparator;
import java.util.List;

import com.railcab.franchise.domain.CoreSettings;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.commission.CashbackCondition;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.CommissionPlan;
import com.railcab.franchise.domain.commission.CommissionPlan.PlanLine;
import com.railcab.franchise.domain.fee.GstTreatment;
import com.railcab.franchise.domain.rule.RuleScope;

/**
 * Builds a commission plan from a command, filling the defaults from the settings. The checks of the lines (they add up, fixed lines
 * first, no negative value, the agent share inside its bounds) are the plan's own, so everything that makes a plan, a saved plan or a
 * package template's lines, is held to the same rule by this one class.
 */
final class CommissionPlanFactory {

    private final CoreSettings core;

    CommissionPlanFactory(CoreSettings core) {
        this.core = core;
    }

    CommissionPlan candidate(String tenantId, String id, RuleScope scope, CommissionPlanUseCase.Command c, int version) {
        if (c.lines() == null || c.lines().isEmpty()) {
            throw FranchiseException.invalid("A commission plan needs lines");
        }
        GstTreatment treatment = c.gstTreatment() == null ? GstTreatment.NOT_APPLICABLE : c.gstTreatment();
        Integer gstBp = treatment == GstTreatment.NOT_APPLICABLE || c.gstRateBp() != null ? c.gstRateBp() : Integer.valueOf(core.defaultGstRateBp());
        boolean agentPercentage = c.lines().stream().anyMatch(l -> l.party() == CommissionParty.AGENT && l.active() && !l.isFixed());
        boolean noBounds = c.agentMinBp() == null && c.agentMaxBp() == null;
        Integer agentMin = agentPercentage && noBounds ? Integer.valueOf(core.agentShareMinBp()) : c.agentMinBp();
        Integer agentMax = agentPercentage && noBounds ? Integer.valueOf(core.agentShareMaxBp()) : c.agentMaxBp();
        List<PlanLine> lines = c.lines().stream().sorted(Comparator.comparing(l -> l.party() == null ? "" : l.party().name())).toList();
        return new CommissionPlan(id, tenantId, scope, version, c.effectiveFrom(), c.effectiveTo(), gstBp, treatment,
                c.roundingMode() == null ? core.defaultRounding() : c.roundingMode(),
                c.remainderParty() == null ? CommissionParty.OWNER : c.remainderParty(),
                c.cashbackCondition() == null ? CashbackCondition.ALWAYS : c.cashbackCondition(),
                c.unearnedCashbackParty() == null ? core.unearnedCashbackParty() : c.unearnedCashbackParty(), agentMin, agentMax, lines);
    }
}
