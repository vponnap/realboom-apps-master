package com.railcab.franchise.application;

import java.time.LocalDate;

import org.springframework.stereotype.Service;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.rule.RuleKind;
import com.railcab.franchise.domain.rule.RuleSummary;
import com.railcab.franchise.domain.rule.RuleSummaryStore;
import com.railcab.franchise.domain.rule.ScopeFilter;

/** Reads the counts through the port; the organization comes from the token, so another organization's rules are never counted. */
@Service
public class RuleSummaryService implements RuleSummaryUseCase {

    private final RuleSummaryStore store;

    public RuleSummaryService(RuleSummaryStore store) {
        this.store = store;
    }

    @Override
    public RuleSummary summary(String tenantId, RuleKind kind, ScopeFilter filter, LocalDate today) {
        if (tenantId == null || tenantId.isBlank()) {
            throw FranchiseException.invalid("The organization is required");
        }
        if (kind == null) {
            throw FranchiseException.invalid("The kind of rule is required");
        }
        if (today == null) {
            throw FranchiseException.invalid("The day is required");
        }
        return store.summarize(tenantId, kind, filter == null ? ScopeFilter.any() : filter, today);
    }
}
