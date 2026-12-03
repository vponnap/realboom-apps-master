package com.railcab.franchise.domain.rule;

import java.time.LocalDate;

/** Read port: counts an organization's rules of one kind by phase, with the same filter the list uses. */
public interface RuleSummaryStore {

    /**
     * @param tenantId the organization; no other organization's rules are ever counted
     * @param filter   narrows the rules like the list does ({@code activeOn} included)
     * @param today    the day the phases are judged on (the caller's local day)
     * @return the counts, all zero when nothing matches
     */
    RuleSummary summarize(String tenantId, RuleKind kind, ScopeFilter filter, LocalDate today);
}
