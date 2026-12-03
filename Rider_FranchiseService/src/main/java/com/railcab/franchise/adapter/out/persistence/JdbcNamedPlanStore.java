package com.railcab.franchise.adapter.out.persistence;

import static com.railcab.franchise.adapter.out.persistence.SqlParams.now;
import static com.railcab.franchise.adapter.out.persistence.SqlParams.tenant;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.named.NamedPlan;
import com.railcab.franchise.domain.named.NamedPlanConstants;
import com.railcab.franchise.domain.named.NamedPlanKind;
import com.railcab.franchise.domain.named.NamedPlanStore;

/** The catalogue of named plans in {@code named_money_plan}. Every query filters on the organization. */
@Repository
class JdbcNamedPlanStore implements NamedPlanStore {

    private static final String COLUMNS = "id, kind, plan_code, name, application_code, version";

    private final NamedParameterJdbcTemplate jdbc;
    private final Clock clock;

    JdbcNamedPlanStore(NamedParameterJdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    public Optional<NamedPlan> find(String tenantId, NamedPlanKind kind, String planCode) {
        return jdbc.query("select " + COLUMNS + " from named_money_plan where tenant_id = :t and kind = :kind and plan_code = :code",
                kinded(tenantId, kind).addValue("code", planCode == null ? "" : planCode.trim().toUpperCase(Locale.ROOT)),
                (rs, i) -> row(tenantId, rs)).stream().findFirst();
    }

    @Override
    public Optional<NamedPlan> findByName(String tenantId, NamedPlanKind kind, String name) {
        return jdbc.query("select " + COLUMNS + " from named_money_plan where tenant_id = :t and kind = :kind and lower(name) = :name",
                kinded(tenantId, kind).addValue("name", name == null ? "" : name.trim().toLowerCase(Locale.ROOT)),
                (rs, i) -> row(tenantId, rs)).stream().findFirst();
    }

    @Override
    public List<NamedPlan> list(String tenantId, NamedPlanKind kind, String applicationCode) {
        MapSqlParameterSource params = kinded(tenantId, kind).addValue("max", NamedPlanConstants.MAX_LIST);
        String where = " where tenant_id = :t and kind = :kind";
        if (applicationCode != null && !applicationCode.isBlank()) {
            where += " and application_code = :app";
            params.addValue("app", applicationCode.trim().toUpperCase(Locale.ROOT));
        }
        return jdbc.query("select " + COLUMNS + " from named_money_plan" + where + " order by lower(name), id limit :max", params,
                (rs, i) -> row(tenantId, rs));
    }

    @Override
    public NamedPlan insert(NamedPlan plan, String actorUserId) {
        try {
            jdbc.update("""
                    insert into named_money_plan (id, tenant_id, kind, plan_code, name, application_code, created_by, created_at, updated_at, version)
                    values (:id, :t, :kind, :code, :name, :app, :actor, :now, :now, 0)""",
                    kinded(plan.tenantId(), plan.kind()).addValue("id", plan.id()).addValue("code", plan.planCode()).addValue("name", plan.name())
                            .addValue("app", plan.applicationCode()).addValue("actor", actorUserId).addValue("now", now(clock)));
        } catch (DuplicateKeyException e) {
            throw taken(plan, e);
        }
        return find(plan.tenantId(), plan.kind(), plan.planCode()).orElseThrow();
    }

    @Override
    public NamedPlan rename(NamedPlan plan, long expectedVersion) {
        int updated;
        try {
            updated = jdbc.update("""
                    update named_money_plan set name = :name, version = version + 1, updated_at = :now
                    where tenant_id = :t and kind = :kind and id = :id and version = :expected""",
                    kinded(plan.tenantId(), plan.kind()).addValue("id", plan.id()).addValue("name", plan.name())
                            .addValue("expected", expectedVersion).addValue("now", now(clock)));
        } catch (DuplicateKeyException e) {
            throw taken(plan, e);
        }
        if (updated == 0) {
            throw FranchiseException.conflict("The plan " + plan.name() + " was changed by someone else; reload it and try again");
        }
        return find(plan.tenantId(), plan.kind(), plan.planCode()).orElseThrow();
    }

    private static MapSqlParameterSource kinded(String tenantId, NamedPlanKind kind) {
        return tenant(tenantId).addValue("kind", kind.name());
    }

    private static NamedPlan row(String tenantId, ResultSet rs) throws SQLException {
        return new NamedPlan(rs.getString("id"), tenantId, NamedPlanKind.valueOf(rs.getString("kind")), rs.getString("plan_code"),
                rs.getString("name"), rs.getString("application_code"), rs.getLong("version"));
    }

    private static FranchiseException taken(NamedPlan plan, DuplicateKeyException cause) {
        return new FranchiseException(FranchiseException.Kind.CONFLICT, "A plan named " + plan.name() + " already exists", cause);
    }
}
