package com.railcab.franchise.adapter.out.persistence;

import static com.railcab.franchise.adapter.out.persistence.SqlParams.likeEscaped;
import static com.railcab.franchise.adapter.out.persistence.SqlParams.now;
import static com.railcab.franchise.adapter.out.persistence.SqlParams.tenant;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.util.List;
import java.util.Optional;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.location.LocationType;
import com.railcab.franchise.domain.named.PlanLinks;
import com.railcab.franchise.domain.packages.PackageTemplate;
import com.railcab.franchise.domain.packages.PackageTemplateStore;

/** Package templates in {@code franchise_package_template}, with the codes of the named plans they pick. Every query filters on the organization. */
@Repository
class JdbcPackageTemplateStore implements PackageTemplateStore {

    private static final String COLUMNS = """
            id, name, application_code, description, active, place_type, fee_plan_code, commission_plan_code, referral_plan_code, version""";

    private final NamedParameterJdbcTemplate jdbc;
    private final Clock clock;

    JdbcPackageTemplateStore(NamedParameterJdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    public PackageTemplate insert(PackageTemplate template, String actorUserId) {
        try {
            jdbc.update("""
                    insert into franchise_package_template (id, tenant_id, name, application_code, description, active,
                        place_type, fee_plan_code, commission_plan_code, referral_plan_code, version, created_by, created_at, updated_at)
                    values (:id, :t, :name, :app, :description, :active, :placeType, :feePlan, :commissionPlan, :referralPlan, 0, :actor,
                        :now, :now)""",
                    values(template).addValue("actor", actorUserId).addValue("now", now(clock)));
        } catch (DuplicateKeyException e) {
            throw taken(template, e);
        }
        return find(template.tenantId(), template.id()).orElseThrow();
    }

    @Override
    public Optional<PackageTemplate> find(String tenantId, String id) {
        return jdbc.query("select " + COLUMNS + " from franchise_package_template where tenant_id = :t and id = :id",
                tenant(tenantId).addValue("id", id), (rs, i) -> row(tenantId, rs)).stream().findFirst();
    }

    @Override
    public PackageTemplate update(PackageTemplate template, long expectedVersion) {
        int updated;
        try {
            updated = jdbc.update("""
                    update franchise_package_template set name = :name, application_code = :app, description = :description, active = :active,
                        place_type = :placeType, fee_plan_code = :feePlan, commission_plan_code = :commissionPlan, referral_plan_code = :referralPlan,
                        version = version + 1, updated_at = :now
                    where tenant_id = :t and id = :id and version = :expected""",
                    values(template).addValue("expected", expectedVersion).addValue("now", now(clock)));
        } catch (DuplicateKeyException e) {
            throw taken(template, e);
        }
        if (updated == 0) {
            throw find(template.tenantId(), template.id()).isPresent()
                    ? FranchiseException.conflict("The package template was changed by someone else; reload it and try again")
                    : FranchiseException.notFound("Package template not found: " + template.id());
        }
        return find(template.tenantId(), template.id()).orElseThrow();
    }

    @Override
    public Paging.Result<PackageTemplate> list(String tenantId, Filter filter, Paging.Query page) {
        MapSqlParameterSource params = tenant(tenantId);
        StringBuilder where = new StringBuilder(" where tenant_id = :t");
        if (filter != null && filter.applicationCode() != null && !filter.applicationCode().isBlank()) {
            where.append(" and application_code = :app");
            params.addValue("app", filter.applicationCode().trim().toUpperCase(java.util.Locale.ROOT));
        }
        if (filter != null && filter.active() != null) {
            where.append(" and active = :active");
            params.addValue("active", filter.active());
        }
        if (filter != null && filter.q() != null && !filter.q().isBlank()) {
            where.append(" and lower(name) like :q escape '!'");
            params.addValue("q", "%" + likeEscaped(filter.q().trim().toLowerCase(java.util.Locale.ROOT)) + "%");
        }
        Long total = jdbc.queryForObject("select count(*) from franchise_package_template" + where, params, Long.class);
        List<PackageTemplate> rows = jdbc.query("select " + COLUMNS + " from franchise_package_template" + where
                + " order by lower(name), id limit :size offset :off", params.addValue("size", page.size()).addValue("off", page.offset()),
                (rs, i) -> row(tenantId, rs));
        return new Paging.Result<>(rows, page.page(), page.size(), total == null ? 0 : total);
    }

    private static MapSqlParameterSource values(PackageTemplate t) {
        return tenant(t.tenantId()).addValue("id", t.id()).addValue("name", t.name()).addValue("app", t.applicationCode())
                .addValue("description", t.description()).addValue("active", t.active())
                .addValue("placeType", t.placeType() == null ? null : t.placeType().name())
                .addValue("feePlan", t.plans().feePlanCode()).addValue("commissionPlan", t.plans().commissionPlanCode())
                .addValue("referralPlan", t.plans().referralPlanCode());
    }

    private static PackageTemplate row(String tenantId, ResultSet rs) throws SQLException {
        return new PackageTemplate(rs.getString("id"), tenantId, rs.getString("name"), rs.getString("application_code"), rs.getString("description"),
                rs.getBoolean("active"), placeType(rs.getString("place_type")),
                new PlanLinks(rs.getString("fee_plan_code"), rs.getString("commission_plan_code"), rs.getString("referral_plan_code")),
                rs.getLong("version"));
    }

    /** The place type stored in a row, or null for none (the column is checked against the enum, so a value is always known). */
    private static LocationType placeType(String stored) {
        return stored == null || stored.isBlank() ? null : LocationType.valueOf(stored);
    }

    private static FranchiseException taken(PackageTemplate template, DuplicateKeyException cause) {
        return new FranchiseException(FranchiseException.Kind.CONFLICT, "A package named " + template.name() + " already exists", cause);
    }
}
