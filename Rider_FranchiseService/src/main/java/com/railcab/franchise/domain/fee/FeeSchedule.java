package com.railcab.franchise.domain.fee;

import java.time.LocalDate;

import com.railcab.franchise.domain.rule.RuleScope;

/**
 * The franchise fee for a scope in a period. A new fee is a new row (a higher {@code scheduleVersion}); franchises already
 * signed keep the terms they were opened with.
 *
 * @param scheduleVersion 1, 2, ... within the scope; assigned when stored
 * @param version         optimistic lock counter, send it back when changing the row
 */
public record FeeSchedule(String id, String tenantId, RuleScope scope, FeeTerms terms, String currency, Integer maxAgents,
                          Integer maxMembers, int scheduleVersion, LocalDate effectiveFrom, LocalDate effectiveTo, long version) {

    /** The same rule with another period. */
    public FeeSchedule withPeriod(LocalDate from, LocalDate to) {
        return new FeeSchedule(id, tenantId, scope, terms, currency, maxAgents, maxMembers, scheduleVersion, from, to, version);
    }
}
