package com.railcab.franchise.adapter.out.persistence;

import static com.railcab.franchise.adapter.out.persistence.ScopedRuleSql.RULE_ORDER;
import static com.railcab.franchise.adapter.out.persistence.ScopedRuleSql.PLACE_SCOPE_MATCH;
import static com.railcab.franchise.adapter.out.persistence.ScopedRuleSql.local;
import static com.railcab.franchise.adapter.out.persistence.ScopedRuleSql.scope;
import static com.railcab.franchise.adapter.out.persistence.ScopedRuleSql.sql;
import static com.railcab.franchise.adapter.out.persistence.SqlParams.now;
import static com.railcab.franchise.adapter.out.persistence.SqlParams.tenant;

import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.commission.CashbackCondition;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.CommissionPlan;
import com.railcab.franchise.domain.commission.CommissionPlan.PlanLine;
import com.railcab.franchise.domain.commission.CommissionPlanStore;
import com.railcab.franchise.domain.fee.FeeValueType;
import com.railcab.franchise.domain.fee.GstTreatment;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.domain.rule.ScopeFilter;

/** Commission plans in {@code commission_plan} and {@code commission_plan_line}. Every query filters on the organization. */
@Repository
class JdbcCommissionPlanStore implements CommissionPlanStore {

    private static final String TABLE = "commission_plan";
    private static final String COLUMNS = """
            id, scope_level, franchise_id, city_code, vertical, place_type, country_code, plan_code, event_type, plan_version, effective_from, effective_to, gst_rate_bp, gst_treatment,
            rounding_mode, remainder_party, cashback_condition, unearned_cashback_party, agent_min_bp, agent_max_bp, version""";

    /** A plan row before its lines are attached. */
    private record Row(String id, RuleScope scope, int planVersion, LocalDate from, LocalDate to, Integer gstBp, GstTreatment gst,
                       RoundingMode rounding, CommissionParty remainder, CashbackCondition cashback, CommissionParty unearned,
                       Integer agentMin, Integer agentMax, long version) {
    }

    private final NamedParameterJdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final Clock clock;
    /** Currency written next to an amount that names none. */
    private final String defaultCurrency;

    /** A store that records amounts in the platform's default currency. */
    JdbcCommissionPlanStore(NamedParameterJdbcTemplate jdbc, TransactionTemplate transaction, Clock clock) {
        this(jdbc, transaction, clock, com.railcab.franchise.domain.FranchiseConstants.DEFAULT_CURRENCY);
    }

    /** @param defaultCurrency the currency written next to an amount whose rule names none (franchise.currency) */
    @org.springframework.beans.factory.annotation.Autowired
    JdbcCommissionPlanStore(NamedParameterJdbcTemplate jdbc, TransactionTemplate transaction, Clock clock,
           @org.springframework.beans.factory.annotation.Value("${franchise.currency:INR}") String defaultCurrency) {
        this.jdbc = jdbc;
        this.transaction = transaction;
        this.clock = clock;
        this.defaultCurrency = defaultCurrency;
    }

    @Override
    public void save(CommissionPlan plan) {
        try {
            transaction.executeWithoutResult(status -> insertRows(plan, plan.version()));
        } catch (DuplicateKeyException e) {
            throw new FranchiseException(FranchiseException.Kind.CONFLICT,
                    "The commission plan for " + plan.vertical() + " already has version " + plan.version(), e);
        }
    }

    @Override
    public CommissionPlan insertNextVersion(CommissionPlan plan) {
        return transaction.execute(status -> {
            ScopedRuleSql.lock(jdbc, TABLE, plan.tenantId(), plan.scope());
            if (ScopedRuleSql.overlaps(jdbc, TABLE, PLACE_SCOPE_MATCH, plan.tenantId(), plan.scope(), plan.effectiveFrom(), plan.effectiveTo(), null)) {
                throw ScopedRuleSql.overlapError();
            }
            int version = ScopedRuleSql.nextVersion(jdbc, TABLE, PLACE_SCOPE_MATCH, "plan_version", plan.tenantId(), plan.scope());
            insertRows(plan, version);
            return find(plan.tenantId(), plan.id()).orElseThrow().plan();
        });
    }

    private void insertRows(CommissionPlan plan, int version) {
        jdbc.update("""
                insert into commission_plan (id, tenant_id, scope_level, franchise_id, city_code, vertical, place_type, country_code, plan_code, event_type, plan_version, effective_from,
                    effective_to, gst_rate_bp, gst_treatment, rounding_mode, remainder_party, cashback_condition, unearned_cashback_party,
                    agent_min_bp, agent_max_bp, version, created_at, updated_at)
                values (:id, :t, :level, :franchise, :city, :vertical, :placeType, :country, :plan, :eventType, :planVersion, :from, :to, :gstBp, :gst, :rounding, :remainder, :cashback,
                    :unearned, :agentMin, :agentMax, 0, :now, :now)""",
                planValues(scope(plan.tenantId(), plan.scope()), plan).addValue("planVersion", version).addValue("now", now(clock)));
        insertLines(plan);
    }

    private void insertLines(CommissionPlan plan) {
        for (PlanLine line : plan.lines()) {
            jdbc.update("""
                    insert into commission_plan_line (plan_id, tenant_id, party, basis_points, min_amount, max_amount, value_type, fixed_amount, active,
                                                      fixed_amount_currency, min_amount_currency, max_amount_currency)
                    values (:plan, :t, :party, :bp, :min, :max, :type, :fixed, :active, :fixedCur, :minCur, :maxCur)""",
                    AmountCurrencySql.add(tenant(plan.tenantId()).addValue("plan", plan.id()).addValue("party", line.party().name())
                            .addValue("bp", line.basisPoints()).addValue("min", line.minAmount()).addValue("max", line.maxAmount())
                            .addValue("type", line.valueType().name()).addValue("fixed", line.fixedAmount()).addValue("active", line.active()),
                            defaultCurrency, line.fixedAmount(), line.minAmount(), line.maxAmount()));
        }
    }

    @Override
    public Optional<CommissionPlan> findEffective(String tenantId, RuleScope scope, LocalDate day) {
        List<Row> rows = jdbc.query("select " + COLUMNS + " from " + TABLE + " where tenant_id = :t and " + PLACE_SCOPE_MATCH
                + " and effective_from <= :day and (effective_to is null or effective_to >= :day) order by plan_version desc limit 1",
                scope(tenantId, scope).addValue("day", sql(day)), (rs, i) -> row(rs));
        return assemble(tenantId, rows).stream().map(Stored::plan).findFirst();
    }

    @Override
    public Optional<Stored> find(String tenantId, String id) {
        List<Row> rows = jdbc.query("select " + COLUMNS + " from " + TABLE + " where tenant_id = :t and id = :id",
                tenant(tenantId).addValue("id", id), (rs, i) -> row(rs));
        return assemble(tenantId, rows).stream().findFirst();
    }

    @Override
    public Stored update(CommissionPlan plan, long expectedVersion) {
        return transaction.execute(status -> {
            ScopedRuleSql.lock(jdbc, TABLE, plan.tenantId(), plan.scope());
            if (ScopedRuleSql.overlaps(jdbc, TABLE, PLACE_SCOPE_MATCH, plan.tenantId(), plan.scope(), plan.effectiveFrom(), plan.effectiveTo(), plan.id())) {
                throw ScopedRuleSql.overlapError();
            }
            int updated = jdbc.update("""
                    update commission_plan set effective_from = :from, effective_to = :to, gst_rate_bp = :gstBp, gst_treatment = :gst,
                        rounding_mode = :rounding, remainder_party = :remainder, cashback_condition = :cashback,
                        unearned_cashback_party = :unearned, agent_min_bp = :agentMin, agent_max_bp = :agentMax,
                        version = version + 1, updated_at = :now
                    where tenant_id = :t and id = :id and version = :expected""",
                    planValues(tenant(plan.tenantId()), plan).addValue("expected", expectedVersion).addValue("now", now(clock)));
            if (updated == 0) {
                throw find(plan.tenantId(), plan.id()).isPresent()
                        ? FranchiseException.conflict("The commission plan was changed by someone else; reload it and try again")
                        : FranchiseException.notFound("Commission plan not found: " + plan.id());
            }
            jdbc.update("delete from commission_plan_line where tenant_id = :t and plan_id = :plan",
                    tenant(plan.tenantId()).addValue("plan", plan.id()));
            insertLines(plan);
            return find(plan.tenantId(), plan.id()).orElseThrow();
        });
    }

    @Override
    public Paging.Result<Stored> list(String tenantId, ScopeFilter filter, Paging.Query page) {
        MapSqlParameterSource params = tenant(tenantId);
        String where = " where tenant_id = :t" + ScopedRuleSql.filter(filter, params);
        Long total = jdbc.queryForObject("select count(*) from " + TABLE + where, params, Long.class);
        List<Row> rows = jdbc.query("select " + COLUMNS + " from " + TABLE + where + " order by " + RULE_ORDER.formatted("plan_version")
                + " limit :size offset :off", params.addValue("size", page.size()).addValue("off", page.offset()), (rs, i) -> row(rs));
        return new Paging.Result<>(assemble(tenantId, rows), page.page(), page.size(), total == null ? 0 : total);
    }

    @Override
    public boolean exists(String tenantId, RuleScope scope) {
        Boolean found = jdbc.queryForObject("select exists(select 1 from " + TABLE + " where tenant_id = :t and " + PLACE_SCOPE_MATCH + ")",
                scope(tenantId, scope), Boolean.class);
        return Boolean.TRUE.equals(found);
    }

    private static MapSqlParameterSource planValues(MapSqlParameterSource params, CommissionPlan plan) {
        return params.addValue("id", plan.id()).addValue("vertical", plan.vertical()).addValue("from", sql(plan.effectiveFrom()))
                .addValue("to", sql(plan.effectiveTo())).addValue("gstBp", plan.gstRateBp()).addValue("gst", plan.gstTreatment().name())
                .addValue("rounding", plan.roundingMode().name()).addValue("remainder", plan.remainderParty().name())
                .addValue("cashback", plan.cashbackCondition().name()).addValue("unearned", plan.unearnedCashbackParty().name())
                .addValue("agentMin", plan.agentMinBp()).addValue("agentMax", plan.agentMaxBp());
    }

    private static Row row(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new Row(rs.getString("id"), ScopedRuleSql.readPlaceScope(rs), rs.getInt("plan_version"), local(rs.getDate("effective_from")),
                local(rs.getDate("effective_to")), (Integer) rs.getObject("gst_rate_bp"), GstTreatment.valueOf(rs.getString("gst_treatment")),
                RoundingMode.valueOf(rs.getString("rounding_mode")), CommissionParty.valueOf(rs.getString("remainder_party")),
                CashbackCondition.valueOf(rs.getString("cashback_condition")), CommissionParty.valueOf(rs.getString("unearned_cashback_party")),
                (Integer) rs.getObject("agent_min_bp"), (Integer) rs.getObject("agent_max_bp"), rs.getLong("version"));
    }

    /** Attaches the lines (one query for all the plans) and builds the plans in the order of the rows. */
    private List<Stored> assemble(String tenantId, List<Row> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<String, List<PlanLine>> lines = new HashMap<>();
        jdbc.query("""
                select plan_id, party, basis_points, min_amount, max_amount, value_type, fixed_amount, active from commission_plan_line
                where tenant_id = :t and plan_id in (:ids) order by party""",
                tenant(tenantId).addValue("ids", rows.stream().map(Row::id).toList()), rs -> {
                    lines.computeIfAbsent(rs.getString("plan_id"), k -> new ArrayList<>()).add(new PlanLine(
                            CommissionParty.valueOf(rs.getString("party")), FeeValueType.valueOf(rs.getString("value_type")),
                            rs.getInt("basis_points"), rs.getBigDecimal("fixed_amount"), rs.getBigDecimal("min_amount"),
                            rs.getBigDecimal("max_amount"), rs.getBoolean("active")));
                });
        return rows.stream().map(r -> new Stored(new CommissionPlan(r.id(), tenantId, r.scope(), r.planVersion(), r.from(), r.to(), r.gstBp(),
                r.gst(), r.rounding(), r.remainder(), r.cashback(), r.unearned(), r.agentMin(), r.agentMax(),
                lines.getOrDefault(r.id(), List.of())), r.version())).toList();
    }
}
