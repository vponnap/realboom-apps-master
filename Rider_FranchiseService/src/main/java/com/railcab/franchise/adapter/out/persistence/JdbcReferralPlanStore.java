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
import com.railcab.franchise.domain.commission.ReferralRate;
import com.railcab.franchise.domain.fee.FeeValueType;
import com.railcab.franchise.domain.referral.ReferralPlan;
import com.railcab.franchise.domain.referral.ReferralPlanStore;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.domain.rule.ScopeFilter;

/** The referral plans in {@code referral_plan}. Every query filters on the organization. */
@Repository
class JdbcReferralPlanStore implements ReferralPlanStore {

    private static final String TABLE = "referral_plan";
    private static final String COLUMNS = """
            id, scope_level, franchise_id, city_code, vertical, plan_code, value_type, basis_points, fixed_amount, min_amount, max_amount, levels,
            max_referrals_per_member, rule_version, effective_from, effective_to, version""";

    private final NamedParameterJdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final Clock clock;
    /** Currency written next to an amount that names none. */
    private final String defaultCurrency;

    /** A store that records amounts in the platform's default currency. */
    JdbcReferralPlanStore(NamedParameterJdbcTemplate jdbc, TransactionTemplate transaction, Clock clock) {
        this(jdbc, transaction, clock, com.railcab.franchise.domain.FranchiseConstants.DEFAULT_CURRENCY);
    }

    /** @param defaultCurrency the currency written next to an amount whose rule names none (franchise.currency) */
    @org.springframework.beans.factory.annotation.Autowired
    JdbcReferralPlanStore(NamedParameterJdbcTemplate jdbc, TransactionTemplate transaction, Clock clock,
           @org.springframework.beans.factory.annotation.Value("${franchise.currency:INR}") String defaultCurrency) {
        this.jdbc = jdbc;
        this.transaction = transaction;
        this.clock = clock;
        this.defaultCurrency = defaultCurrency;
    }

    @Override
    public ReferralPlan insert(ReferralPlan p) {
        return transaction.execute(status -> {
            ScopedRuleSql.lock(jdbc, TABLE, p.tenantId(), p.scope());
            if (ScopedRuleSql.overlaps(jdbc, TABLE, p.tenantId(), p.scope(), p.effectiveFrom(), p.effectiveTo(), null)) {
                throw ScopedRuleSql.overlapError();
            }
            int ruleVersion = ScopedRuleSql.nextVersion(jdbc, TABLE, "rule_version", p.tenantId(), p.scope());
            jdbc.update("""
                    insert into referral_plan (id, tenant_id, scope_level, franchise_id, city_code, vertical, plan_code, value_type, basis_points,
                        fixed_amount, min_amount, max_amount, levels, max_referrals_per_member, rule_version, effective_from, effective_to,
                        version, created_at, updated_at, fixed_amount_currency, min_amount_currency, max_amount_currency)
                    values (:id, :t, :level, :franchise, :city, :vertical, :plan, :type, :bp, :fixed, :min, :max, :levels, :maxRef, :ruleVersion,
                        :from, :to, 0, :now, :now, :fixedCur, :minCur, :maxCur)""",
                    values(scope(p.tenantId(), p.scope()), p).addValue("ruleVersion", ruleVersion).addValue("now", now(clock)));
            return find(p.tenantId(), p.id()).orElseThrow();
        });
    }

    @Override
    public Optional<ReferralPlan> find(String tenantId, String id) {
        return jdbc.query("select " + COLUMNS + " from " + TABLE + " where tenant_id = :t and id = :id", tenant(tenantId).addValue("id", id),
                mapper(tenantId)).stream().findFirst();
    }

    @Override
    public ReferralPlan update(ReferralPlan p, long expectedVersion) {
        return transaction.execute(status -> {
            ScopedRuleSql.lock(jdbc, TABLE, p.tenantId(), p.scope());
            if (ScopedRuleSql.overlaps(jdbc, TABLE, p.tenantId(), p.scope(), p.effectiveFrom(), p.effectiveTo(), p.id())) {
                throw ScopedRuleSql.overlapError();
            }
            int updated = jdbc.update("""
                    update referral_plan set value_type = :type, basis_points = :bp, fixed_amount = :fixed, min_amount = :min, max_amount = :max,
                        fixed_amount_currency = :fixedCur, min_amount_currency = :minCur, max_amount_currency = :maxCur,
                        max_referrals_per_member = :maxRef, effective_from = :from, effective_to = :to, version = version + 1, updated_at = :now
                    where tenant_id = :t and id = :id and version = :expected""",
                    values(tenant(p.tenantId()), p).addValue("expected", expectedVersion).addValue("now", now(clock)));
            if (updated == 0) {
                throw find(p.tenantId(), p.id()).isPresent()
                        ? FranchiseException.conflict("The referral plan was changed by someone else; reload it and try again")
                        : FranchiseException.notFound("Referral plan not found: " + p.id());
            }
            return find(p.tenantId(), p.id()).orElseThrow();
        });
    }

    @Override
    public Optional<ReferralPlan> findEffective(String tenantId, RuleScope scope, LocalDate day) {
        return jdbc.query("select " + COLUMNS + " from " + TABLE + " where tenant_id = :t and " + SCOPE_MATCH
                + " and effective_from <= :day and (effective_to is null or effective_to >= :day) order by rule_version desc limit 1",
                scope(tenantId, scope).addValue("day", sql(day)), mapper(tenantId)).stream().findFirst();
    }

    @Override
    public Paging.Result<ReferralPlan> list(String tenantId, ScopeFilter filter, Paging.Query page) {
        MapSqlParameterSource params = tenant(tenantId);
        String where = " where tenant_id = :t" + ScopedRuleSql.filter(filter, params);
        Long total = jdbc.queryForObject("select count(*) from " + TABLE + where, params, Long.class);
        List<ReferralPlan> items = jdbc.query("select " + COLUMNS + " from " + TABLE + where + " order by " + RULE_ORDER.formatted("rule_version")
                + " limit :size offset :off", params.addValue("size", page.size()).addValue("off", page.offset()), mapper(tenantId));
        return new Paging.Result<>(items, page.page(), page.size(), total == null ? 0 : total);
    }

    private MapSqlParameterSource values(MapSqlParameterSource params, ReferralPlan p) {
        ReferralRate r = p.rate();
        AmountCurrencySql.add(params, defaultCurrency, r.fixedAmount(), r.minAmount(), r.maxAmount());
        return params.addValue("id", p.id()).addValue("type", r.valueType().name()).addValue("bp", r.basisPoints())
                .addValue("fixed", r.fixedAmount()).addValue("min", r.minAmount()).addValue("max", r.maxAmount()).addValue("levels", p.levels())
                .addValue("maxRef", p.maxReferralsPerMember()).addValue("from", sql(p.effectiveFrom())).addValue("to", sql(p.effectiveTo()));
    }

    private static RowMapper<ReferralPlan> mapper(String tenantId) {
        return (rs, row) -> new ReferralPlan(rs.getString("id"), tenantId, ScopedRuleSql.readScope(rs),
                new ReferralRate(FeeValueType.valueOf(rs.getString("value_type")), rs.getInt("basis_points"), rs.getBigDecimal("fixed_amount"),
                        rs.getBigDecimal("min_amount"), rs.getBigDecimal("max_amount")),
                rs.getInt("levels"), (Integer) rs.getObject("max_referrals_per_member"), rs.getInt("rule_version"),
                local(rs.getDate("effective_from")), local(rs.getDate("effective_to")), rs.getLong("version"));
    }
}
