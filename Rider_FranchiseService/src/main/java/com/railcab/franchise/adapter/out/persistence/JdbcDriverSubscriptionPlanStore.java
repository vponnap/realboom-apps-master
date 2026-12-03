package com.railcab.franchise.adapter.out.persistence;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.railcab.franchise.domain.subscription.DriverSubscriptionConstants;
import com.railcab.franchise.domain.subscription.DriverSubscriptionPlan;
import com.railcab.franchise.domain.subscription.DriverSubscriptionPlanStore;
import com.railcab.franchise.domain.subscription.SubscriptionPeriod;

/** {@link DriverSubscriptionPlanStore} on {@code driver_subscription_plan} (V32). Every statement filters on the organization. */
@Repository
class JdbcDriverSubscriptionPlanStore implements DriverSubscriptionPlanStore {

    private static final String COLUMNS = "id, tenant_id, franchise_id, name, period, price, currency, cashback_percent, active, "
            + "effective_from, effective_to, version";

    private static final RowMapper<DriverSubscriptionPlan> ROW = (rs, n) -> new DriverSubscriptionPlan(rs.getString("id"),
            rs.getString("tenant_id"), rs.getString("franchise_id"), rs.getString("name"), SubscriptionPeriod.valueOf(rs.getString("period")),
            rs.getBigDecimal("price"), rs.getString("currency"), rs.getBigDecimal("cashback_percent"), rs.getBoolean("active"),
            rs.getObject("effective_from", LocalDate.class), rs.getObject("effective_to", LocalDate.class), rs.getLong("version"));

    private final NamedParameterJdbcTemplate jdbc;

    JdbcDriverSubscriptionPlanStore(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void insert(DriverSubscriptionPlan plan, String actorUserId, Instant at) {
        jdbc.update("""
                insert into driver_subscription_plan (id, tenant_id, franchise_id, name, period, price, currency, cashback_percent, active,
                                                      effective_from, effective_to, version, created_by, created_at, updated_by, updated_at)
                values (:id, :t, :franchise, :name, :period, :price, :currency, :cashback, :active, :from, :to, :version, :actor, :at,
                        :actor, :at)""", params(plan).addValue("version", plan.version()).addValue("actor", actorUserId)
                .addValue("at", Timestamp.from(at)));
    }

    @Override
    public boolean update(DriverSubscriptionPlan plan, long expectedVersion, String actorUserId, Instant at) {
        return jdbc.update("""
                update driver_subscription_plan set name = :name, price = :price, currency = :currency, cashback_percent = :cashback,
                       active = :active, effective_from = :from, effective_to = :to, version = version + 1, updated_by = :actor,
                       updated_at = :at
                where tenant_id = :t and id = :id and version = :expected""", params(plan).addValue("expected", expectedVersion)
                .addValue("actor", actorUserId).addValue("at", Timestamp.from(at))) == 1;
    }

    @Override
    public Optional<DriverSubscriptionPlan> find(String tenantId, String planId) {
        return jdbc.query("select " + COLUMNS + " from driver_subscription_plan where tenant_id = :t and id = :id",
                new MapSqlParameterSource("t", tenantId).addValue("id", planId), ROW).stream().findFirst();
    }

    @Override
    public List<DriverSubscriptionPlan> findAll(String tenantId, Collection<String> planIds) {
        if (planIds.isEmpty()) {
            return List.of();
        }
        return jdbc.query("select " + COLUMNS + " from driver_subscription_plan where tenant_id = :t and id in (:ids)",
                new MapSqlParameterSource("t", tenantId).addValue("ids", List.copyOf(planIds)), ROW);
    }

    @Override
    public List<DriverSubscriptionPlan> list(String tenantId, String franchiseId, boolean includeInactive) {
        StringBuilder sql = new StringBuilder("select " + COLUMNS + " from driver_subscription_plan where tenant_id = :t");
        MapSqlParameterSource params = new MapSqlParameterSource("t", tenantId).addValue("max", DriverSubscriptionConstants.MAX_PLANS_LISTED);
        if (franchiseId != null) {
            sql.append(" and franchise_id = :franchise");
            params.addValue("franchise", franchiseId);
        }
        if (!includeInactive) {
            sql.append(" and active");
        }
        sql.append(" order by franchise_id nulls first, period, effective_from desc, id limit :max");
        return jdbc.query(sql.toString(), params, ROW);
    }

    @Override
    public List<DriverSubscriptionPlan> inForce(String tenantId, LocalDate day) {
        return jdbc.query("select " + COLUMNS + " " + """
                 from driver_subscription_plan
                where tenant_id = :t and active and effective_from <= :day and (effective_to is null or effective_to >= :day)
                order by effective_from desc, id limit :max""",
                new MapSqlParameterSource("t", tenantId).addValue("day", Date.valueOf(day))
                        .addValue("max", DriverSubscriptionConstants.MAX_PLANS_LISTED), ROW);
    }

    private static MapSqlParameterSource params(DriverSubscriptionPlan p) {
        return new MapSqlParameterSource("id", p.id()).addValue("t", p.tenantId()).addValue("franchise", p.franchiseId())
                .addValue("name", p.name()).addValue("period", p.period().name()).addValue("price", p.price())
                .addValue("currency", p.currency()).addValue("cashback", p.cashbackPercent()).addValue("active", p.active())
                .addValue("from", Date.valueOf(p.effectiveFrom()))
                .addValue("to", p.effectiveTo() == null ? null : Date.valueOf(p.effectiveTo()), java.sql.Types.DATE);
    }
}
