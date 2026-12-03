package com.railcab.franchise.adapter.out.persistence;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.railcab.franchise.domain.FranchiseConstants;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.demand.DemandVoteStore;

/**
 * Demand votes on PostgreSQL ({@code location_demand_vote}, V11). A repeated vote hits the unique key and changes nothing. The
 * planning view adds each vote to its place and to every place above it (so a district shows its towns' votes), keeps the
 * places directly under the asked parent, and looks up in one more query which of those a franchise already covers.
 */
@Repository
class JdbcDemandVoteStore implements DemandVoteStore {

    private static final String INSERT_SQL = """
            insert into location_demand_vote (id, tenant_id, location_id, application_code, user_id, intent, created_at)
            values (:id, :t, :location, :app, :user, :intent, :at)
            on conflict (tenant_id, location_id, application_code, user_id) do nothing""";

    /**
     * The votes counted per place and intent first, then added to every place above (a depth limit stops a damaged parent loop):
     * the work grows with the places voted for, not with the votes. The application code is stored upper case, so the index
     * on (tenant, application, time) serves the filter.
     */
    private static final String SUMMARY_SQL = """
            with recursive base as (
                select v.location_id, v.intent, count(*) as n
                from location_demand_vote v
                where v.tenant_id = :t and v.application_code = :app
                  and (cast(:from as timestamptz) is null or v.created_at >= cast(:from as timestamptz))
                  and (cast(:to as timestamptz) is null or v.created_at < cast(:to as timestamptz))
                group by v.location_id, v.intent),
            chain(intent, n, place_id, parent_id, depth) as (
                select b.intent, b.n, l.id, l.parent_id, 0
                from base b join location l on l.id = b.location_id
                union all
                select c.intent, c.n, l.id, l.parent_id, c.depth + 1
                from chain c join location l on l.id = c.parent_id
                where c.depth < 32),
            counted as (
                select place_id, sum(n) as total,
                       coalesce(sum(n) filter (where intent = 'CUSTOMER'), 0) as customers,
                       coalesce(sum(n) filter (where intent = 'PROVIDER'), 0) as providers,
                       coalesce(sum(n) filter (where intent = 'PARTNER'), 0) as partners
                from chain group by place_id)
            select l.id, l.code, l.name, l.type, c.total, c.customers, c.providers, c.partners, count(*) over () as matching
            from counted c join location l on l.id = c.place_id
            where (cast(:parent as varchar) is null and l.parent_id is null) or l.parent_id = cast(:parent as varchar)
            order by c.total desc, l.name, l.id
            limit :size offset :offset""";

    /** For each asked place, the nearest active franchise of the organization holding it or a place above it. */
    private static final String COVERING_SQL = """
            with recursive up(start_id, id, parent_id, depth) as (
                select id, id, parent_id, 0 from location where id in (:ids)
                union all
                select up.start_id, l.id, l.parent_id, up.depth + 1 from up join location l on l.id = up.parent_id where up.depth < 32)
            select distinct on (up.start_id) up.start_id, f.code
            from up
            join franchise_application fa on fa.location_id = up.id and fa.tenant_id = :t and upper(fa.application_code) = upper(:app)
            join franchise f on f.id = fa.franchise_id and f.tenant_id = :t and f.status = :active
            order by up.start_id, up.depth, f.code""";

    /** Each of the person's votes gets its own anonymous id, so the unique key still holds and nothing links them together. */
    private static final String ERASE_SQL = """
            update location_demand_vote set user_id = :prefix || md5(id || random()::text || clock_timestamp()::text)
            where user_id = :user""";

    private final NamedParameterJdbcTemplate jdbc;

    JdbcDemandVoteStore(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean record(Vote vote) {
        return jdbc.update(INSERT_SQL, new MapSqlParameterSource("id", UUID.randomUUID().toString())
                .addValue("t", vote.tenantId())
                .addValue("location", vote.locationId())
                .addValue("app", vote.applicationCode())
                .addValue("user", vote.userId())
                .addValue("intent", vote.intent().name())
                .addValue("at", Timestamp.from(vote.at()))) > 0;
    }

    @Override
    public int eraseVoter(String userId) {
        return jdbc.update(ERASE_SQL, new MapSqlParameterSource("user", userId)
                .addValue("prefix", com.railcab.franchise.domain.demand.DemandConstants.ERASED_VOTER_PREFIX));
    }

    @Override
    public Paging.Result<PlaceDemand> summary(String tenantId, Filter filter, Paging.Query paging) {
        MapSqlParameterSource params = new MapSqlParameterSource("t", tenantId)
                .addValue("app", filter.applicationCode())
                .addValue("parent", filter.parentId())
                .addValue("from", filter.from() == null ? null : Timestamp.from(filter.from()))
                .addValue("to", filter.to() == null ? null : Timestamp.from(filter.to()))
                .addValue("size", paging.size())
                .addValue("offset", paging.offset());
        List<PlaceDemand> rows = new ArrayList<>();
        long[] matching = {0};
        jdbc.query(SUMMARY_SQL, params, rs -> {
            matching[0] = rs.getLong("matching");
            rows.add(new PlaceDemand(rs.getString("id"), rs.getString("code"), rs.getString("name"), rs.getString("type"),
                    rs.getLong("total"), rs.getLong("customers"), rs.getLong("providers"), rs.getLong("partners"), null));
        });
        Map<String, String> covering = covering(tenantId, filter.applicationCode(), rows.stream().map(PlaceDemand::locationId).toList());
        List<PlaceDemand> items = rows.stream().map(r -> new PlaceDemand(r.locationId(), r.code(), r.name(), r.type(), r.total(),
                r.customers(), r.providers(), r.partners(), covering.get(r.locationId()))).toList();
        return new Paging.Result<>(items, paging.page(), paging.size(), matching[0]);
    }

    @Override
    public java.util.Optional<String> coveringFranchise(String tenantId, String applicationCode, String locationId) {
        return java.util.Optional.ofNullable(covering(tenantId, applicationCode, List.of(locationId)).get(locationId));
    }

    private Map<String, String> covering(String tenantId, String applicationCode, List<String> placeIds) {
        Map<String, String> found = new HashMap<>();
        if (placeIds.isEmpty()) {
            return found;
        }
        jdbc.query(COVERING_SQL, new MapSqlParameterSource("ids", placeIds).addValue("t", tenantId).addValue("app", applicationCode)
                .addValue("active", FranchiseConstants.STATUS_ACTIVE), rs -> {
            found.put(rs.getString(1), rs.getString(2));
        });
        return found;
    }
}
