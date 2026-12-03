package com.railcab.franchise.adapter.out.persistence;

import static com.railcab.franchise.adapter.out.persistence.SqlParams.now;
import static com.railcab.franchise.adapter.out.persistence.SqlParams.tenant;

import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.railcab.franchise.domain.FranchiseConstants;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.driver.AddedDriver;
import com.railcab.franchise.domain.driver.DriverFranchise;
import com.railcab.franchise.domain.driver.DriverFranchiseOption;
import com.railcab.franchise.domain.driver.DriverMember;
import com.railcab.franchise.domain.driver.DriverMembershipStore;
import com.railcab.franchise.domain.driver.NewDriver;

/**
 * Drivers of franchises in {@code franchise_member} (member_type DRIVER, application BESTRIDE_RIDER_APP). Every query filters on
 * the organization and on the member type, so drivers and agents never mix. "One ACTIVE driver membership per person and
 * organization" is the unique index {@code uk_franchise_member_active_driver} (V30), so two parallel adds cannot both win.
 */
@Repository
class JdbcDriverMembershipStore implements DriverMembershipStore {

    /** The nearest place of a city type at or above the franchise's place, else that place itself (null without a place). */
    private static final String SELECT_OPTIONS = """
            select f.id, f.code, city.id as city_id, city.name as city_name
            from franchise f
            join franchise_application fa on fa.franchise_id = f.id and fa.tenant_id = :t and upper(fa.application_code) = upper(:app)
            left join lateral (
                with recursive up(id, parent_id, type, name, depth) as (
                    select l.id, l.parent_id, l.type, l.name, 0 from location l where l.id = fa.location_id
                    union all
                    select l.id, l.parent_id, l.type, l.name, up.depth + 1 from location l join up on l.id = up.parent_id
                    where up.depth < :maxDepth)
                select up.id, up.name from up
                order by case when up.type in (:cityTypes) then 0 else 1 end, up.depth
                limit 1) city on true
            where f.tenant_id = :t and f.status = :active
            order by lower(city.name) nulls last, upper(f.code), f.id
            limit :limit""";

    private static final String DRIVER_COLUMNS = "m.id, m.franchise_id, m.user_id, m.name, m.phone, m.email, m.onboarded_at";

    private final NamedParameterJdbcTemplate jdbc;
    private final Clock clock;

    JdbcDriverMembershipStore(NamedParameterJdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    public AddedDriver addDriver(String tenantId, NewDriver driver) {
        String id = UUID.randomUUID().toString();
        // ON CONFLICT DO NOTHING: an existing ACTIVE driver membership (here or in another franchise) leaves the insert out without
        // aborting the transaction; the row read next says which case it was.
        jdbc.update("""
                insert into franchise_member (id, tenant_id, franchise_id, user_id, member_type, application_code, role_code, status,
                                              name, email, phone, onboarded_at, version)
                values (:id, :t, :franchise, :user, :driver, :app, null, :memberActive, :name, :email, :phone, :now, 0)
                on conflict do nothing""",
                params(tenantId).addValue("id", id).addValue("franchise", driver.franchiseId()).addValue("user", driver.userId())
                        .addValue("app", FranchiseConstants.DRIVER_APPLICATION_CODE).addValue("name", driver.name())
                        .addValue("email", driver.email()).addValue("phone", driver.phone()).addValue("now", now(clock)));
        List<String[]> active = jdbc.query("""
                select m.id, m.franchise_id from franchise_member m
                where m.tenant_id = :t and m.user_id = :user and m.member_type = :driver and m.status = :memberActive""",
                params(tenantId).addValue("user", driver.userId()), (rs, row) -> new String[] {rs.getString(1), rs.getString(2)});
        String[] existing = active.stream().findFirst()
                .orElseThrow(() -> FranchiseException.conflict("The driver could not be added to the franchise"));
        if (!existing[1].equals(driver.franchiseId())) {
            throw FranchiseException.conflict("The driver already rides for another franchise of the organization");
        }
        return new AddedDriver(existing[0], existing[1], driver.userId(), existing[0].equals(id));
    }

    @Override
    public boolean removeDriver(String tenantId, String franchiseId, String userId) {
        return jdbc.update("""
                update franchise_member set status = :removed, version = version + 1
                where tenant_id = :t and franchise_id = :franchise and user_id = :user and member_type = :driver
                  and status = :memberActive""",
                params(tenantId).addValue("franchise", franchiseId).addValue("user", userId)
                        .addValue("removed", FranchiseConstants.MEMBER_REMOVED)) > 0;
    }

    @Override
    public Optional<DriverFranchise> activeFranchiseOfDriver(String tenantId, String userId) {
        return jdbc.query("""
                select f.id, f.code, m.onboarded_at from franchise_member m
                  join franchise f on f.id = m.franchise_id
                where m.tenant_id = :t and f.tenant_id = :t and m.user_id = :user and m.member_type = :driver
                  and m.status = :memberActive and f.status = :active
                order by m.onboarded_at, f.id
                limit 1""", params(tenantId).addValue("user", userId),
                (rs, row) -> new DriverFranchise(rs.getString("id"), rs.getString("code"), rs.getTimestamp("onboarded_at").toInstant()))
                .stream().findFirst();
    }

    @Override
    public Paging.Result<DriverMember> drivers(String tenantId, String franchiseId, Paging.Query page) {
        MapSqlParameterSource params = params(tenantId).addValue("franchise", franchiseId).addValue("size", page.size())
                .addValue("off", page.offset());
        String where = " from franchise_member m where m.tenant_id = :t and m.franchise_id = :franchise and m.member_type = :driver"
                + " and m.status = :memberActive";
        Long total = jdbc.queryForObject("select count(*)" + where, params, Long.class);
        List<DriverMember> items = jdbc.query("select " + DRIVER_COLUMNS + where + " order by lower(m.name), m.id limit :size offset :off",
                params, (rs, row) -> new DriverMember(rs.getString("id"), rs.getString("franchise_id"), rs.getString("user_id"),
                        rs.getString("name"), rs.getString("phone"), rs.getString("email"), rs.getTimestamp("onboarded_at").toInstant()));
        return new Paging.Result<>(items, page.page(), page.size(), total == null ? 0 : total);
    }

    @Override
    public List<DriverFranchiseOption> franchiseOptions(String tenantId, String applicationCode, int limit) {
        return jdbc.query(SELECT_OPTIONS, params(tenantId).addValue("app", applicationCode).addValue("limit", limit)
                        .addValue("maxDepth", FranchiseConstants.MAX_PLACE_DEPTH)
                        .addValue("cityTypes", List.copyOf(FranchiseConstants.DRIVER_CITY_PLACE_TYPES)),
                (rs, row) -> new DriverFranchiseOption(rs.getString("id"), rs.getString("code"), rs.getString("city_id"),
                        rs.getString("city_name")));
    }

    private static MapSqlParameterSource params(String tenantId) {
        return tenant(tenantId).addValue("active", FranchiseConstants.STATUS_ACTIVE)
                .addValue("memberActive", FranchiseConstants.MEMBER_ACTIVE).addValue("driver", FranchiseConstants.MEMBER_TYPE_DRIVER);
    }
}
