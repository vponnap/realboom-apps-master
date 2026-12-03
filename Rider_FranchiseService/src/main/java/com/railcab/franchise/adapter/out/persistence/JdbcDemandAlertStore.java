package com.railcab.franchise.adapter.out.persistence;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.railcab.franchise.domain.FranchiseConstants;
import com.railcab.franchise.domain.demand.DemandAlertStore;

/**
 * The demand alert on PostgreSQL: counts each place's own votes per application in the period ({@code location_demand_vote},
 * V11), leaves out the places an active franchise of the organization covers (the place or one above it) and those reported
 * within the repeat period, and remembers each report in {@code demand_alert_sent} (V17).
 */
@Repository
class JdbcDemandAlertStore implements DemandAlertStore {

    private static final String TENANTS_SQL = """
            select distinct tenant_id from location_demand_vote where created_at >= :since order by tenant_id limit :max""";

    /** A depth limit stops a damaged parent loop, as in the planning view. Application codes are stored upper case. */
    private static final String HOT_SQL = """
            with recursive hot as (
                select v.location_id, v.application_code, count(*) as votes
                from location_demand_vote v
                where v.tenant_id = :t and v.created_at >= :since
                group by v.location_id, v.application_code
                having count(*) >= :threshold),
            up(location_id, application_code, id, parent_id, depth) as (
                select h.location_id, h.application_code, l.id, l.parent_id, 0 from hot h join location l on l.id = h.location_id
                union all
                select up.location_id, up.application_code, l.id, l.parent_id, up.depth + 1
                from up join location l on l.id = up.parent_id where up.depth < 32),
            covered as (
                select distinct up.location_id, up.application_code
                from up
                join franchise_application fa on fa.location_id = up.id and fa.tenant_id = :t
                     and upper(fa.application_code) = up.application_code
                join franchise f on f.id = fa.franchise_id and f.tenant_id = :t and f.status = :active)
            select h.location_id, l.code, l.name, l.type, h.application_code, h.votes
            from hot h join location l on l.id = h.location_id
            where not exists (select 1 from covered c where c.location_id = h.location_id and c.application_code = h.application_code)
              and not exists (select 1 from demand_alert_sent s where s.tenant_id = :t and s.location_id = h.location_id
                              and s.application_code = h.application_code and s.alerted_at >= :repeatSince)
            order by h.votes desc, l.name, l.id, h.application_code
            limit :limit""";

    /** Inserts the first report, or moves an old one forward; a report within the repeat period is left alone (0 rows). */
    private static final String CLAIM_SQL = """
            insert into demand_alert_sent (tenant_id, location_id, application_code, votes, alerted_at)
            values (:t, :location, :app, :votes, :now)
            on conflict (tenant_id, location_id, application_code) do update
                set votes = excluded.votes, alerted_at = excluded.alerted_at
                where demand_alert_sent.alerted_at < :repeatSince""";

    private final NamedParameterJdbcTemplate jdbc;

    JdbcDemandAlertStore(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<String> tenantsWithVotesSince(Instant since, int max) {
        return jdbc.queryForList(TENANTS_SQL, new MapSqlParameterSource("since", Timestamp.from(since)).addValue("max", max), String.class);
    }

    @Override
    public List<HotPlace> hotPlaces(String tenantId, Instant since, int threshold, Instant repeatSince, int limit) {
        MapSqlParameterSource params = new MapSqlParameterSource("t", tenantId)
                .addValue("since", Timestamp.from(since))
                .addValue("threshold", threshold)
                .addValue("repeatSince", Timestamp.from(repeatSince))
                .addValue("active", FranchiseConstants.STATUS_ACTIVE)
                .addValue("limit", limit);
        return jdbc.query(HOT_SQL, params, (rs, i) -> new HotPlace(rs.getString("location_id"), rs.getString("code"),
                rs.getString("name"), rs.getString("type"), rs.getString("application_code"), rs.getLong("votes")));
    }

    @Override
    public boolean claim(String tenantId, HotPlace place, Instant now, Instant repeatSince) {
        return jdbc.update(CLAIM_SQL, new MapSqlParameterSource("t", tenantId)
                .addValue("location", place.locationId())
                .addValue("app", place.applicationCode())
                .addValue("votes", place.votes())
                .addValue("now", Timestamp.from(now))
                .addValue("repeatSince", Timestamp.from(repeatSince))) > 0;
    }
}
