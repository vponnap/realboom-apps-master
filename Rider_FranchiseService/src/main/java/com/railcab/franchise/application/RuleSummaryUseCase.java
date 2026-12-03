package com.railcab.franchise.application;

import java.time.LocalDate;

import com.railcab.franchise.domain.rule.RuleKind;
import com.railcab.franchise.domain.rule.RuleSummary;
import com.railcab.franchise.domain.rule.ScopeFilter;

/** Counts an organization's money rules by phase for the summary cards of the rule lists. */
public interface RuleSummaryUseCase {

    /**
     * @param today the day the phases are judged on; the caller's local day, so the cards agree with the Status column
     * @throws com.railcab.franchise.domain.FranchiseException (INVALID) when the organization, the kind or the day is missing
     */
    RuleSummary summary(String tenantId, RuleKind kind, ScopeFilter filter, LocalDate today);
}
