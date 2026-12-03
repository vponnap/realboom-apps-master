package com.railcab.franchise.adapter.out.persistence;

import static com.railcab.franchise.adapter.out.persistence.SqlParams.now;
import static com.railcab.franchise.adapter.out.persistence.SqlParams.tenant;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.FranchisePlan;
import com.railcab.franchise.domain.FranchisePlanStore;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.location.LocationType;
import com.railcab.franchise.domain.plan.PlanFilter;
import com.railcab.franchise.domain.plan.PlanScope;

/** Franchise plans in {@code franchise_plan}. Every query filters on the organization; the places they point at are shared. */
@Repository
class JdbcFranchisePlanStore implements FranchisePlanStore {

    private static final String AREA_TAKEN = "A plan for this application and area already exists";

    /** The plan with its place and the places above it (and, for a type default, the place it is under), for filtering by place. */
    private static final String FROM = """
            from franchise_plan fp
            left join location lx on lx.id = fp.location_id
            left join location lp on lp.id = lx.parent_id
            left join location lg on lg.id = lp.parent_id
            left join location lh on lh.id = lg.parent_id
            left join location sx on sx.id = fp.scope_location_id
            left join location sp on sp.id = sx.parent_id
            left join location sg on sg.id = sp.parent_id
            left join location sh on sh.id = sg.parent_id""";

    private static final String COLUMNS = """
            fp.id, fp.application_code, fp.country_code, fp.country_name, fp.state_code, fp.state_name, fp.city, fp.district_code,
            fp.agent_limit, fp.fee, fp.currency, fp.plan_scope, fp.location_id, lx.type as location_type, fp.scope_type, fp.scope_location_id""";

    private static final String ORDER = " order by fp.application_code, fp.country_code, fp.state_code, fp.city, fp.id";

    private static final RowMapper<FranchisePlan> PLAN = (rs, row) -> {
        LocationType placeType = type(rs.getString("location_type"));
        return new FranchisePlan(rs.getString("id"), rs.getString("application_code"), rs.getString("country_code"),
                rs.getString("country_name"), rs.getString("state_code"), rs.getString("state_name"), rs.getString("city"),
                rs.getString("district_code"), rs.getInt("agent_limit"), rs.getBigDecimal("fee"), rs.getString("currency"),
                PlanScope.valueOf(rs.getString("plan_scope")), rs.getString("location_id"), placeType,
                placeType == null ? null : placeType.level(), type(rs.getString("scope_type")), rs.getString("scope_location_id"), "",
                List.of());
    };

    private final NamedParameterJdbcTemplate jdbc;
    private final Clock clock;

    JdbcFranchisePlanStore(NamedParameterJdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    public List<FranchisePlan> list(String tenantId) {
        return jdbc.query("select " + COLUMNS + " " + FROM + " where fp.tenant_id = :t" + ORDER, tenant(tenantId), PLAN);
    }

    @Override
    public Paging.Result<FranchisePlan> search(String tenantId, PlanFilter filter, Paging.Query page) {
        MapSqlParameterSource params = tenant(tenantId);
        StringBuilder where = new StringBuilder(" where fp.tenant_id = :t");
        if (filter.applicationCode() != null) {
            where.append(" and fp.application_code = :app");
            params.addValue("app", filter.applicationCode());
        }
        if (filter.scope() != null) {
            where.append(" and fp.plan_scope = :scope");
            params.addValue("scope", filter.scope().name());
        }
        if (filter.locationType() != null) {
            where.append(" and (lx.type = :type or fp.scope_type = :type)");
            params.addValue("type", filter.locationType().name());
        }
        if (filter.level() != null) {
            where.append(" and (lx.type in (:levelTypes) or fp.scope_type in (:levelTypes))");
            params.addValue("levelTypes", Arrays.stream(LocationType.values()).filter(t -> t.level() == filter.level()).map(Enum::name).toList());
        }
        if (filter.stateId() != null) {
            where.append(" and :state in (lx.id, lp.id, lg.id, lh.id, sx.id, sp.id, sg.id, sh.id)");
            params.addValue("state", filter.stateId());
        }
        if (filter.districtId() != null) {
            where.append(" and :district in (lx.id, lp.id, lg.id, lh.id, sx.id, sp.id, sg.id, sh.id)");
            params.addValue("district", filter.districtId());
        }
        if (filter.text() != null && !filter.text().isBlank()) {
            where.append(" and lower(concat_ws(' ', fp.application_code, fp.country_name, fp.state_name, fp.city, lx.name, lp.name, lg.name,"
                    + " sx.name, sp.name)) like :q escape '!'");
            params.addValue("q", "%" + SqlParams.likeEscaped(filter.text().trim().toLowerCase(Locale.ROOT)) + "%");
        }
        Long total = jdbc.queryForObject("select count(*) " + FROM + where, params, Long.class);
        List<FranchisePlan> items = jdbc.query("select " + COLUMNS + " " + FROM + where + ORDER + " limit :size offset :off",
                params.addValue("size", page.size()).addValue("off", page.offset()), PLAN);
        return new Paging.Result<>(items, page.page(), page.size(), total == null ? 0 : total);
    }

    @Override
    public Optional<FranchisePlan> find(String tenantId, String planId) {
        return jdbc.query("select " + COLUMNS + " " + FROM + " where fp.tenant_id = :t and fp.id = :id", tenant(tenantId).addValue("id", planId),
                PLAN).stream().findFirst();
    }

    @Override
    public FranchisePlan insert(String tenantId, FranchisePlan plan) {
        String id = UUID.randomUUID().toString();
        try {
            jdbc.update("""
                    insert into franchise_plan (id, tenant_id, application_code, country_code, country_name, state_code, state_name, city,
                                                district_code, agent_limit, fee, currency, plan_scope, location_id, scope_type,
                                                scope_location_id, version, created_at, updated_at)
                    values (:id, :t, :app, :country, :countryName, :state, :stateName, :city, :district, :limit, :fee, :currency, :scope,
                            :location, :scopeType, :scopeLocation, 0, :now, :now)""",
                    values(tenantId, plan).addValue("id", id).addValue("now", now(clock)));
        } catch (DuplicateKeyException e) {
            // Another request added the same scope between the check and the insert; the unique index decided.
            throw new FranchiseException(FranchiseException.Kind.CONFLICT, AREA_TAKEN, e);
        }
        return plan.withId(id);
    }

    @Override
    public boolean update(String tenantId, FranchisePlan plan) {
        try {
            return jdbc.update("""
                    update franchise_plan set application_code = :app, country_code = :country, country_name = :countryName,
                           state_code = :state, state_name = :stateName, city = :city, district_code = :district, agent_limit = :limit,
                           fee = :fee, currency = :currency, plan_scope = :scope, location_id = :location, scope_type = :scopeType,
                           scope_location_id = :scopeLocation, version = version + 1, updated_at = :now
                    where id = :id and tenant_id = :t""",
                    values(tenantId, plan).addValue("id", plan.id()).addValue("now", now(clock))) > 0;
        } catch (DuplicateKeyException e) {
            throw new FranchiseException(FranchiseException.Kind.CONFLICT, AREA_TAKEN, e);
        }
    }

    @Override
    public boolean delete(String tenantId, String planId) {
        return jdbc.update("delete from franchise_plan where id = :id and tenant_id = :t", tenant(tenantId).addValue("id", planId)) > 0;
    }

    @Override
    public boolean existsSameScope(String tenantId, FranchisePlan plan) {
        MapSqlParameterSource params = tenant(tenantId).addValue("app", plan.applicationCode()).addValue("except", plan.id() == null ? "" : plan.id());
        String scopeMatch = switch (plan.scope()) {
            case PLACE -> {
                params.addValue("location", plan.locationId());
                yield "plan_scope = 'PLACE' and location_id = :location";
            }
            case TYPE_DEFAULT -> {
                params.addValue("country", plan.countryCode()).addValue("scopeLocation", plan.scopeLocationId() == null ? "" : plan.scopeLocationId())
                        .addValue("scopeType", plan.scopeType().name());
                yield "plan_scope = 'TYPE_DEFAULT' and country_code = :country and coalesce(scope_location_id, '') = :scopeLocation"
                        + " and scope_type = :scopeType";
            }
            case GENERAL, COUNTRY -> {
                params.addValue("country", plan.countryCode() == null ? "" : plan.countryCode());
                yield "plan_scope in ('GENERAL', 'COUNTRY') and country_code = :country";
            }
        };
        Integer count = jdbc.queryForObject("select count(*) from franchise_plan where tenant_id = :t and application_code = :app and "
                + scopeMatch + " and id <> :except", params, Integer.class);
        return count != null && count > 0;
    }

    @Override
    public List<FranchisePlan> candidates(String tenantId, String applicationCode, String countryCode, Collection<String> locationIds,
                                          LocationType scopeType) {
        List<String> ids = locationIds.isEmpty() ? List.of("") : new ArrayList<>(locationIds);
        return jdbc.query("select " + COLUMNS + " " + FROM + " " + """
                where fp.tenant_id = :t and fp.application_code = :app and (
                       fp.plan_scope = 'GENERAL'
                    or (fp.plan_scope = 'COUNTRY' and fp.country_code = :country)
                    or (fp.plan_scope = 'PLACE' and fp.location_id in (:ids))
                    or (fp.plan_scope = 'TYPE_DEFAULT' and fp.scope_type = :type and fp.country_code = :country
                        and (fp.scope_location_id is null or fp.scope_location_id in (:ids))))""",
                tenant(tenantId).addValue("app", applicationCode).addValue("country", countryCode == null ? "" : countryCode)
                        .addValue("ids", ids).addValue("type", scopeType == null ? "" : scopeType.name()), PLAN);
    }

    private static MapSqlParameterSource values(String tenantId, FranchisePlan plan) {
        return tenant(tenantId).addValue("app", plan.applicationCode()).addValue("country", plan.countryCode())
                .addValue("countryName", plan.countryName()).addValue("state", plan.stateCode()).addValue("stateName", plan.stateName())
                .addValue("city", plan.city()).addValue("district", plan.districtCode()).addValue("limit", plan.agentLimit())
                .addValue("fee", plan.fee()).addValue("currency", plan.currency()).addValue("scope", plan.scope().name())
                .addValue("location", plan.locationId()).addValue("scopeType", plan.scopeType() == null ? null : plan.scopeType().name())
                .addValue("scopeLocation", plan.scopeLocationId());
    }

    private static LocationType type(String value) {
        return value == null ? null : LocationType.valueOf(value);
    }
}
