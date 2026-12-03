package com.railcab.franchise.adapter.out.persistence;

import static com.railcab.franchise.adapter.out.persistence.ScopedRuleSql.RULE_ORDER;
import static com.railcab.franchise.adapter.out.persistence.ScopedRuleSql.SCOPE_MATCH;
import static com.railcab.franchise.adapter.out.persistence.ScopedRuleSql.local;
import static com.railcab.franchise.adapter.out.persistence.ScopedRuleSql.scope;
import static com.railcab.franchise.adapter.out.persistence.ScopedRuleSql.sql;
import static com.railcab.franchise.adapter.out.persistence.SqlParams.now;
import static com.railcab.franchise.adapter.out.persistence.SqlParams.tenant;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.fee.FeeTerms;
import com.railcab.franchise.domain.fee.FeeValueType;
import com.railcab.franchise.domain.fee.GstTreatment;
import com.railcab.franchise.domain.fee.PercentageBase;
import com.railcab.franchise.domain.payout.PayoutRule;
import com.railcab.franchise.domain.payout.PayoutRuleStore;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.domain.rule.ScopeFilter;

/** The payout rules in {@code payout_rule}. Every query filters on the organization. */
@Repository
class JdbcPayoutRuleStore implements PayoutRuleStore {

    private static final String TABLE = "payout_rule";
    private static final String COLUMNS = """
            id, scope_level, franchise_id, city_code, vertical, plan_code, minimum_amount, fee_type, fee_amount, fee_percentage_bp, percentage_base,
            fee_min_amount, fee_max_amount, gst_treatment, gst_rate_bp, currency, rule_version, effective_from, effective_to, version""";

    private final NamedParameterJdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final Clock clock;

    JdbcPayoutRuleStore(NamedParameterJdbcTemplate jdbc, TransactionTemplate transaction, Clock clock) {
        this.jdbc = jdbc;
        this.transaction = transaction;
        this.clock = clock;
    }

    @Override
    public PayoutRule insert(PayoutRule r) {
        return transaction.execute(status -> {
            ScopedRuleSql.lock(jdbc, TABLE, r.tenantId(), r.scope());
            if (ScopedRuleSql.overlaps(jdbc, TABLE, r.tenantId(), r.scope(), r.effectiveFrom(), r.effectiveTo(), null)) {
                throw ScopedRuleSql.overlapError();
            }
            int ruleVersion = ScopedRuleSql.nextVersion(jdbc, TABLE, "rule_version", r.tenantId(), r.scope());
            jdbc.update("""
                    insert into payout_rule (id, tenant_id, scope_level, franchise_id, city_code, vertical, plan_code, minimum_amount, fee_type, fee_amount,
                        fee_percentage_bp, percentage_base, fee_min_amount, fee_max_amount, gst_treatment, gst_rate_bp, currency, rule_version,
                        effective_from, effective_to, version, created_at, updated_at)
                    values (:id, :t, :level, :franchise, :city, :vertical, :plan, :minimum, :feeType, :feeAmount, :feeBp, :base, :feeMin, :feeMax, :gst,
                        :gstBp, :currency, :ruleVersion, :from, :to, 0, :now, :now)""",
                    values(scope(r.tenantId(), r.scope()), r).addValue("ruleVersion", ruleVersion).addValue("now", now(clock)));
            return find(r.tenantId(), r.id()).orElseThrow();
        });
    }

    @Override
    public Optional<PayoutRule> find(String tenantId, String id) {
        return jdbc.query("select " + COLUMNS + " from " + TABLE + " where tenant_id = :t and id = :id", tenant(tenantId).addValue("id", id),
                mapper(tenantId)).stream().findFirst();
    }

    @Override
    public PayoutRule update(PayoutRule r, long expectedVersion) {
        return transaction.execute(status -> {
            ScopedRuleSql.lock(jdbc, TABLE, r.tenantId(), r.scope());
            if (ScopedRuleSql.overlaps(jdbc, TABLE, r.tenantId(), r.scope(), r.effectiveFrom(), r.effectiveTo(), r.id())) {
                throw ScopedRuleSql.overlapError();
            }
            int updated = jdbc.update("""
                    update payout_rule set minimum_amount = :minimum, fee_type = :feeType, fee_amount = :feeAmount, fee_percentage_bp = :feeBp,
                        percentage_base = :base, fee_min_amount = :feeMin, fee_max_amount = :feeMax, gst_treatment = :gst, gst_rate_bp = :gstBp,
                        currency = :currency, effective_from = :from, effective_to = :to, version = version + 1, updated_at = :now
                    where tenant_id = :t and id = :id and version = :expected""",
                    values(tenant(r.tenantId()), r).addValue("expected", expectedVersion).addValue("now", now(clock)));
            if (updated == 0) {
                throw find(r.tenantId(), r.id()).isPresent()
                        ? FranchiseException.conflict("The payout rule was changed by someone else; reload it and try again")
                        : FranchiseException.notFound("Payout rule not found: " + r.id());
            }
            return find(r.tenantId(), r.id()).orElseThrow();
        });
    }

    @Override
    public Optional<PayoutRule> findEffective(String tenantId, RuleScope scope, LocalDate day) {
        return jdbc.query("select " + COLUMNS + " from " + TABLE + " where tenant_id = :t and " + SCOPE_MATCH
                + " and effective_from <= :day and (effective_to is null or effective_to >= :day) order by rule_version desc limit 1",
                scope(tenantId, scope).addValue("day", sql(day)), mapper(tenantId)).stream().findFirst();
    }

    @Override
    public Paging.Result<PayoutRule> list(String tenantId, ScopeFilter filter, Paging.Query page) {
        MapSqlParameterSource params = tenant(tenantId);
        String where = " where tenant_id = :t" + ScopedRuleSql.filter(filter, params);
        Long total = jdbc.queryForObject("select count(*) from " + TABLE + where, params, Long.class);
        List<PayoutRule> items = jdbc.query("select " + COLUMNS + " from " + TABLE + where + " order by " + RULE_ORDER.formatted("rule_version")
                + " limit :size offset :off", params.addValue("size", page.size()).addValue("off", page.offset()), mapper(tenantId));
        return new Paging.Result<>(items, page.page(), page.size(), total == null ? 0 : total);
    }

    private static MapSqlParameterSource values(MapSqlParameterSource params, PayoutRule r) {
        FeeTerms f = r.fee();
        return params.addValue("id", r.id()).addValue("minimum", r.minimumAmount())
                .addValue("feeType", f == null ? null : f.feeType().name()).addValue("feeAmount", f == null ? null : f.fixedAmount())
                .addValue("feeBp", f == null ? null : f.percentageBp())
                .addValue("base", f == null || f.percentageBase() == null ? null : f.percentageBase().name())
                .addValue("feeMin", f == null ? null : f.minAmount()).addValue("feeMax", f == null ? null : f.maxAmount())
                .addValue("gst", f == null ? null : f.gstTreatment().name()).addValue("gstBp", f == null ? null : f.gstRateBp())
                .addValue("currency", r.currency()).addValue("from", sql(r.effectiveFrom())).addValue("to", sql(r.effectiveTo()));
    }

    private static RowMapper<PayoutRule> mapper(String tenantId) {
        return (rs, row) -> {
            FeeTerms fee = rs.getString("fee_type") == null ? null
                    : new FeeTerms(FeeValueType.valueOf(rs.getString("fee_type")), rs.getBigDecimal("fee_amount"),
                            (Integer) rs.getObject("fee_percentage_bp"),
                            rs.getString("percentage_base") == null ? null : PercentageBase.valueOf(rs.getString("percentage_base")),
                            rs.getBigDecimal("fee_min_amount"), rs.getBigDecimal("fee_max_amount"),
                            GstTreatment.valueOf(rs.getString("gst_treatment")), (Integer) rs.getObject("gst_rate_bp"));
            return new PayoutRule(rs.getString("id"), tenantId, ScopedRuleSql.readScope(rs), rs.getBigDecimal("minimum_amount"), fee,
                    rs.getString("currency"), rs.getInt("rule_version"), local(rs.getDate("effective_from")), local(rs.getDate("effective_to")),
                    rs.getLong("version"));
        };
    }
}
