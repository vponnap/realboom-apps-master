package com.railcab.franchise.adapter.out.persistence;

import static com.railcab.franchise.adapter.out.persistence.ScopedRuleSql.sql;
import static com.railcab.franchise.adapter.out.persistence.SqlParams.tenant;

import java.time.LocalDate;
import java.util.Map;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.railcab.franchise.domain.rule.RuleKind;
import com.railcab.franchise.domain.rule.RuleSummary;
import com.railcab.franchise.domain.rule.RuleSummaryStore;
import com.railcab.franchise.domain.rule.ScopeFilter;

/**
 * Counts the rules of {@code franchise_fee_schedule}, {@code commission_plan}, {@code referral_plan} and {@code payout_rule} by phase in
 * one query each. Every query filters on the organization; the tables are this class's own constants, never user input.
 */
@Repository
class JdbcRuleSummaryStore implements RuleSummaryStore {

    private static final Map<RuleKind, String> TABLES = Map.of(
            RuleKind.FEE_SCHEDULE, "franchise_fee_schedule",
            RuleKind.COMMISSION_PLAN, "commission_plan",
            RuleKind.REFERRAL_PLAN, "referral_plan",
            RuleKind.PAYOUT_RULE, "payout_rule");

    private final NamedParameterJdbcTemplate jdbc;

    JdbcRuleSummaryStore(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public RuleSummary summarize(String tenantId, RuleKind kind, ScopeFilter filter, LocalDate today) {
        MapSqlParameterSource params = tenant(tenantId).addValue("today", sql(today));
        String query = "select count(*) as total,"
                + " count(*) filter (where effective_from <= cast(:today as date) and (effective_to is null or effective_to >= cast(:today as date))) as in_force,"
                + " count(*) filter (where effective_from > cast(:today as date)) as upcoming,"
                + " count(*) filter (where effective_from <= cast(:today as date) and effective_to < cast(:today as date)) as ended"
                + " from " + TABLES.get(kind) + " where tenant_id = :t" + ScopedRuleSql.filter(filter, params);
        RuleSummary found = jdbc.queryForObject(query, params, (rs, i) ->
                new RuleSummary(rs.getLong("total"), rs.getLong("in_force"), rs.getLong("upcoming"), rs.getLong("ended")));
        return found == null ? new RuleSummary(0, 0, 0, 0) : found;
    }
}
