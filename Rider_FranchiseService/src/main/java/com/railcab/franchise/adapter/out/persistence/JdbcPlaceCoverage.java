package com.railcab.franchise.adapter.out.persistence;

import java.util.Optional;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.railcab.franchise.domain.FranchiseConstants;
import com.railcab.franchise.domain.PlaceCoverage;
import com.railcab.franchise.domain.onboarding.OnboardingStatus;

/**
 * Coverage on PostgreSQL: walks from the place up its parents (nearest first) and takes the first ACTIVE franchise of the
 * organization holding one of them for the application. A franchise still ONBOARDING (not yet activated) receives no sales
 * (decision D4, docs/FRANCHISE_PLAN.md). A read only, without locks: it answers which franchise operates a
 * sale, while place claims keep their own locking in {@link JdbcFranchiseStore}.
 */
@Repository
class JdbcPlaceCoverage implements PlaceCoverage {

    /** The place and every place above it with its distance; the depth limit stops a damaged parent loop. */
    private static final String COVERING_SQL = """
            with recursive up(id, parent_id, depth) as (
                select id, parent_id, 0 from location where id = :location
                union
                select l.id, l.parent_id, up.depth + 1 from location l join up on l.id = up.parent_id where up.depth < 32)
            select f.id, f.code, fa.location_id
            from franchise_application fa
            join franchise f on f.id = fa.franchise_id
            join up on up.id = fa.location_id
            where fa.tenant_id = :t and f.tenant_id = :t and upper(fa.application_code) = upper(:app) and f.status = :active
              and f.onboarding_status = :onboarded
            order by up.depth, f.code
            limit 1""";

    private final NamedParameterJdbcTemplate jdbc;

    JdbcPlaceCoverage(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<CoveringFranchise> coveringFranchise(String tenantId, String applicationCode, String locationId) {
        MapSqlParameterSource params = new MapSqlParameterSource("t", tenantId)
                .addValue("app", applicationCode)
                .addValue("location", locationId)
                .addValue("active", FranchiseConstants.STATUS_ACTIVE)
                .addValue("onboarded", OnboardingStatus.ONBOARDED.name());
        return jdbc.query(COVERING_SQL, params, (rs, row) -> new CoveringFranchise(rs.getString(1), rs.getString(2), rs.getString(3)))
                .stream().findFirst();
    }
}
