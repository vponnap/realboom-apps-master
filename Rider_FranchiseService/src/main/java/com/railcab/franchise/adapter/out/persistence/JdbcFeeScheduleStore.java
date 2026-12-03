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
import com.railcab.franchise.domain.fee.FeeSchedule;
import com.railcab.franchise.domain.fee.FeeScheduleStore;
import com.railcab.franchise.domain.fee.FeeTerms;
import com.railcab.franchise.domain.fee.FeeValueType;
import com.railcab.franchise.domain.fee.GstTreatment;
import com.railcab.franchise.domain.fee.PercentageBase;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.domain.rule.ScopeFilter;

/** The fee schedule in {@code franchise_fee_schedule}. Every query filters on the organization. */
@Repository
class JdbcFeeScheduleStore implements FeeScheduleStore {

    private static final String TABLE = "franchise_fee_schedule";
    private static final String COLUMNS = """
            id, scope_level, franchise_id, city_code, vertical, plan_code, fee_type, fee_amount, fee_percentage_bp, percentage_base, fee_min_amount,
            fee_max_amount, gst_treatment, gst_rate_bp, currency, max_agents, max_members, rule_version, effective_from, effective_to, version""";

    private final NamedParameterJdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final Clock clock;

    JdbcFeeScheduleStore(NamedParameterJdbcTemplate jdbc, TransactionTemplate transaction, Clock clock) {
        this.jdbc = jdbc;
        this.transaction = transaction;
        this.clock = clock;
    }

    @Override
    public FeeSchedule insert(FeeSchedule s) {
        return transaction.execute(status -> {
            ScopedRuleSql.lock(jdbc, TABLE, s.tenantId(), s.scope());
            if (ScopedRuleSql.overlaps(jdbc, TABLE, s.tenantId(), s.scope(), s.effectiveFrom(), s.effectiveTo(), null)) {
                throw ScopedRuleSql.overlapError();
            }
            int ruleVersion = ScopedRuleSql.nextVersion(jdbc, TABLE, "rule_version", s.tenantId(), s.scope());
            jdbc.update("""
                    insert into franchise_fee_schedule (id, tenant_id, scope_level, franchise_id, city_code, vertical, plan_code, fee_type, fee_amount,
                        fee_percentage_bp, percentage_base, fee_min_amount, fee_max_amount, gst_treatment, gst_rate_bp, currency, max_agents,
                        max_members, rule_version, effective_from, effective_to, version, created_at, updated_at)
                    values (:id, :t, :level, :franchise, :city, :vertical, :plan, :feeType, :feeAmount, :feeBp, :base, :min, :max, :gst, :gstBp,
                        :currency, :maxAgents, :maxMembers, :ruleVersion, :from, :to, 0, :now, :now)""",
                    values(scope(s.tenantId(), s.scope()), s).addValue("ruleVersion", ruleVersion).addValue("now", now(clock)));
            return find(s.tenantId(), s.id()).orElseThrow();
        });
    }

    @Override
    public Optional<FeeSchedule> find(String tenantId, String id) {
        return jdbc.query("select " + COLUMNS + " from " + TABLE + " where tenant_id = :t and id = :id", tenant(tenantId).addValue("id", id),
                mapper(tenantId)).stream().findFirst();
    }

    @Override
    public FeeSchedule update(FeeSchedule s, long expectedVersion) {
        return transaction.execute(status -> {
            ScopedRuleSql.lock(jdbc, TABLE, s.tenantId(), s.scope());
            if (ScopedRuleSql.overlaps(jdbc, TABLE, s.tenantId(), s.scope(), s.effectiveFrom(), s.effectiveTo(), s.id())) {
                throw ScopedRuleSql.overlapError();
            }
            int updated = jdbc.update("""
                    update franchise_fee_schedule set fee_type = :feeType, fee_amount = :feeAmount, fee_percentage_bp = :feeBp,
                        percentage_base = :base, fee_min_amount = :min, fee_max_amount = :max, gst_treatment = :gst, gst_rate_bp = :gstBp,
                        currency = :currency, max_agents = :maxAgents, max_members = :maxMembers, effective_from = :from, effective_to = :to,
                        version = version + 1, updated_at = :now
                    where tenant_id = :t and id = :id and version = :expected""",
                    values(tenant(s.tenantId()), s).addValue("expected", expectedVersion).addValue("now", now(clock)));
            if (updated == 0) {
                throw find(s.tenantId(), s.id()).isPresent()
                        ? FranchiseException.conflict("The fee schedule was changed by someone else; reload it and try again")
                        : FranchiseException.notFound("Fee schedule not found: " + s.id());
            }
            return find(s.tenantId(), s.id()).orElseThrow();
        });
    }

    @Override
    public Optional<FeeSchedule> findEffective(String tenantId, RuleScope scope, LocalDate day) {
        return jdbc.query("select " + COLUMNS + " from " + TABLE + " where tenant_id = :t and " + SCOPE_MATCH
                + " and effective_from <= :day and (effective_to is null or effective_to >= :day) order by rule_version desc limit 1",
                scope(tenantId, scope).addValue("day", sql(day)), mapper(tenantId)).stream().findFirst();
    }

    @Override
    public Paging.Result<FeeSchedule> list(String tenantId, ScopeFilter filter, Paging.Query page) {
        MapSqlParameterSource params = tenant(tenantId);
        String where = " where tenant_id = :t" + ScopedRuleSql.filter(filter, params);
        Long total = jdbc.queryForObject("select count(*) from " + TABLE + where, params, Long.class);
        List<FeeSchedule> items = jdbc.query("select " + COLUMNS + " from " + TABLE + where + " order by " + RULE_ORDER.formatted("rule_version")
                + " limit :size offset :off", params.addValue("size", page.size()).addValue("off", page.offset()), mapper(tenantId));
        return new Paging.Result<>(items, page.page(), page.size(), total == null ? 0 : total);
    }

    private static MapSqlParameterSource values(MapSqlParameterSource params, FeeSchedule s) {
        FeeTerms t = s.terms();
        return params.addValue("id", s.id()).addValue("feeType", t.feeType().name()).addValue("feeAmount", t.fixedAmount())
                .addValue("feeBp", t.percentageBp()).addValue("base", t.percentageBase() == null ? null : t.percentageBase().name())
                .addValue("min", t.minAmount()).addValue("max", t.maxAmount()).addValue("gst", t.gstTreatment().name())
                .addValue("gstBp", t.gstRateBp()).addValue("currency", s.currency()).addValue("maxAgents", s.maxAgents())
                .addValue("maxMembers", s.maxMembers()).addValue("from", sql(s.effectiveFrom())).addValue("to", sql(s.effectiveTo()));
    }

    private static RowMapper<FeeSchedule> mapper(String tenantId) {
        return (rs, row) -> new FeeSchedule(rs.getString("id"), tenantId, ScopedRuleSql.readScope(rs),
                new FeeTerms(FeeValueType.valueOf(rs.getString("fee_type")), rs.getBigDecimal("fee_amount"),
                        (Integer) rs.getObject("fee_percentage_bp"),
                        rs.getString("percentage_base") == null ? null : PercentageBase.valueOf(rs.getString("percentage_base")),
                        rs.getBigDecimal("fee_min_amount"), rs.getBigDecimal("fee_max_amount"),
                        GstTreatment.valueOf(rs.getString("gst_treatment")), (Integer) rs.getObject("gst_rate_bp")),
                rs.getString("currency"), (Integer) rs.getObject("max_agents"), (Integer) rs.getObject("max_members"),
                rs.getInt("rule_version"), local(rs.getDate("effective_from")), local(rs.getDate("effective_to")), rs.getLong("version"));
    }
}
