package com.railcab.franchise.adapter.out.persistence;

import static com.railcab.franchise.adapter.out.persistence.SqlParams.now;
import static com.railcab.franchise.adapter.out.persistence.SqlParams.tenant;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.railcab.franchise.domain.FranchiseConstants;
import com.railcab.franchise.domain.FranchiseRoleIds;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels;
import com.railcab.franchise.domain.FranchiseModels.AgentView;
import com.railcab.franchise.domain.FranchiseModels.ApplicationView;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.FranchiseStore;
import com.railcab.franchise.domain.PlaceHold;

/**
 * Franchises in {@code franchise}, their applications with fee and agent places in {@code franchise_application}, and the
 * agents placed in them in {@code franchise_member}. Every query filters on the organization.
 */
@Repository
class JdbcFranchiseStore implements FranchiseStore {

    private static final String SELECT_FRANCHISE_ANY = """
            select f.id, f.code, f.owner_user_id, f.status, f.created_at, f.onboarding_status
            from franchise f
            where f.tenant_id = :t""";

    private static final String SELECT_FRANCHISE = SELECT_FRANCHISE_ANY + " and f.status = :active";

    /**
     * A place is used while the agent's membership is ACTIVE, or PENDING and not yet expired. Only agents use places: every
     * franchise_member query of this store reads member_type = AGENT ({@code :type}); drivers are kept by JdbcDriverMembershipStore.
     */
    private static final String SELECT_APPLICATIONS = """
            select fa.franchise_id, fa.application_code, fa.agent_limit, fa.fee, fa.currency, fa.location_id,
                   (select l.name from location l where l.id = fa.location_id) as location_name,
                   (select count(*) from franchise_member m
                    where m.franchise_id = fa.franchise_id and m.application_code = fa.application_code and m.member_type = :type
                      and (m.status = :memberActive or (m.status = :memberPending and m.reserved_until > :now))) as agent_count
            from franchise_application fa
            where fa.tenant_id = :t and fa.franchise_id in (:ids)
            order by fa.application_code""";

    private final NamedParameterJdbcTemplate jdbc;
    private final Clock clock;

    JdbcFranchiseStore(NamedParameterJdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    public void insert(String tenantId, String franchiseId, String code, String ownerUserId,
                       com.railcab.franchise.domain.onboarding.OnboardingStatus onboardingStatus) {
        try {
            jdbc.update("""
                    insert into franchise (id, tenant_id, code, owner_user_id, status, version, created_at, updated_at, onboarding_status)
                    values (:id, :t, :code, :owner, :active, 0, :now, :now, :onboarding)""",
                    params(tenantId).addValue("id", franchiseId).addValue("code", code).addValue("owner", ownerUserId).addValue("now", now(clock))
                            .addValue("onboarding", onboardingStatus.name()));
        } catch (DuplicateKeyException e) {
            throw new FranchiseException(FranchiseException.Kind.CONFLICT, "A franchise with the code " + code + " already exists", e);
        }
    }

    @Override
    public void addApplication(String tenantId, String franchiseId, String applicationCode, int agentLimit, BigDecimal fee, String currency,
                               String locationId) {
        try {
            jdbc.update("""
                    insert into franchise_application (id, tenant_id, franchise_id, application_code, agent_limit, fee, currency, location_id, version, created_at)
                    values (:id, :t, :franchise, :app, :limit, :fee, :currency, :location, 0, :now)""",
                    tenant(tenantId).addValue("id", UUID.randomUUID().toString()).addValue("franchise", franchiseId).addValue("app", applicationCode)
                            .addValue("limit", agentLimit).addValue("fee", fee).addValue("currency", currency).addValue("location", locationId)
                            .addValue("now", now(clock)));
        } catch (DuplicateKeyException e) {
            throw new FranchiseException(FranchiseException.Kind.CONFLICT, "This franchise already has " + applicationCode, e);
        }
    }

    @Override
    public boolean updateApplication(String tenantId, String franchiseId, String applicationCode, int agentLimit, BigDecimal fee) {
        return jdbc.update("""
                update franchise_application set agent_limit = :limit, fee = :fee, version = version + 1
                where tenant_id = :t and franchise_id = :franchise and application_code = :app""",
                tenant(tenantId).addValue("franchise", franchiseId).addValue("app", applicationCode).addValue("limit", agentLimit)
                        .addValue("fee", fee)) > 0;
    }

    @Override
    public boolean setApplicationLocation(String tenantId, String franchiseId, String applicationCode, String locationId) {
        return jdbc.update("""
                update franchise_application set location_id = :location, version = version + 1
                where tenant_id = :t and franchise_id = :franchise and application_code = :app""",
                tenant(tenantId).addValue("franchise", franchiseId).addValue("app", applicationCode).addValue("location", locationId)) > 0;
    }

    @Override
    public Optional<String> holderOfPlaceForUpdate(String tenantId, String applicationCode, String locationId) {
        // Locks the shared place row: claims of one place queue up here, whichever organization or franchise they come from.
        jdbc.query("select id from location where id = :location for update", new MapSqlParameterSource("location", locationId),
                (rs, row) -> rs.getString(1));
        return jdbc.query("""
                select f.code from franchise_application fa join franchise f on f.id = fa.franchise_id
                where fa.tenant_id = :t and f.tenant_id = :t and upper(fa.application_code) = upper(:app) and fa.location_id = :location
                  and f.status = :active
                order by f.code limit 1""",
                params(tenantId).addValue("app", applicationCode).addValue("location", locationId), (rs, row) -> rs.getString(1)).stream().findFirst();
    }

    /** The place, every place above it and every place below it; UNION (not UNION ALL) so a damaged parent loop still ends. */
    private static final String PLACE_FAMILY = """
            with recursive up(id, parent_id) as (
                select id, parent_id from location where id = :location
                union
                select l.id, l.parent_id from location l join up on l.id = up.parent_id),
            down(id) as (
                select id from location where id = :location
                union
                select l.id from location l join down on l.parent_id = down.id)""";

    @Override
    public Optional<PlaceHold> overlappingHolderForUpdate(String tenantId, String applicationCode, String locationId, String ownFranchiseCode) {
        // Locks the place and all its ancestors, in id order so two claims cannot deadlock: a claim of a state and a claim of a
        // district inside it both lock the state's row, so they queue up whichever organization or franchise they come from.
        jdbc.query(PLACE_FAMILY + " select l.id from location l where l.id in (select id from up) order by l.id for update",
                new MapSqlParameterSource("location", locationId), (rs, row) -> rs.getString(1));
        return jdbc.query(PLACE_FAMILY + """
                select f.code, loc.name,
                       case when fa.location_id = :location then 'SAME'
                            when fa.location_id in (select id from up) then 'CONTAINS_CLAIMED'
                            else 'INSIDE_CLAIMED' end as relation
                from franchise_application fa
                join franchise f on f.id = fa.franchise_id
                join location loc on loc.id = fa.location_id
                where fa.tenant_id = :t and f.tenant_id = :t and upper(fa.application_code) = upper(:app)
                  and f.status = :active
                  and (cast(:own as varchar) is null or upper(f.code) <> upper(cast(:own as varchar)))
                  and (fa.location_id in (select id from up) or fa.location_id in (select id from down))
                order by case when fa.location_id = :location then 0
                              when fa.location_id in (select id from up) then 1 else 2 end, f.code
                limit 1""",
                params(tenantId).addValue("app", applicationCode).addValue("location", locationId).addValue("own", ownFranchiseCode),
                (rs, row) -> new PlaceHold(rs.getString("code"), rs.getString("name"), PlaceHold.Relation.valueOf(rs.getString("relation"))))
                .stream().findFirst();
    }

    @Override
    public Optional<FranchiseView> find(String tenantId, String franchiseId) {
        return load(tenantId, SELECT_FRANCHISE + " and f.id = :id", params(tenantId).addValue("id", franchiseId)).stream().findFirst();
    }

    @Override
    public Optional<FranchiseView> findIncludingClosed(String tenantId, String franchiseId) {
        return load(tenantId, SELECT_FRANCHISE_ANY + " and f.id = :id", params(tenantId).addValue("id", franchiseId)).stream().findFirst();
    }

    @Override
    public Optional<FranchiseView> findAnyStatus(String tenantId, String franchiseId) {
        return load(tenantId, SELECT_FRANCHISE_ANY + " and f.id = :id", params(tenantId).addValue("id", franchiseId)).stream().findFirst();
    }

    @Override
    public Optional<FranchiseView> findAnyStatusForUpdate(String tenantId, String franchiseId) {
        jdbc.query("select id from franchise where id = :id and tenant_id = :t for update",
                tenant(tenantId).addValue("id", franchiseId), (rs, row) -> rs.getString(1));
        return findAnyStatus(tenantId, franchiseId);
    }

    @Override
    public List<FranchiseView> listAnyStatus(String tenantId) {
        return load(tenantId, SELECT_FRANCHISE_ANY + " order by f.code", params(tenantId));
    }

    @Override
    public boolean setStatus(String tenantId, String franchiseId, String status) {
        return jdbc.update("update franchise set status = :status, updated_at = :now, version = version + 1 where id = :id and tenant_id = :t",
                params(tenantId).addValue("id", franchiseId).addValue("status", status)) > 0;
    }

    @Override
    public Optional<String> parentOf(String tenantId, String franchiseId) {
        return jdbc.queryForList("select parent_franchise_id from franchise where id = :id and tenant_id = :t and parent_franchise_id is not null",
                params(tenantId).addValue("id", franchiseId), String.class).stream().findFirst();
    }

    @Override
    public List<String> childrenOf(String tenantId, String franchiseId) {
        return jdbc.queryForList("select id from franchise where tenant_id = :t and parent_franchise_id = :id order by upper(code)",
                params(tenantId).addValue("id", franchiseId), String.class);
    }

    @Override
    public List<String> descendantIds(String tenantId, String franchiseId) {
        // UNION (not UNION ALL) so a damaged parent loop still ends.
        return jdbc.queryForList("""
                with recursive below(id) as (
                    select id from franchise where tenant_id = :t and parent_franchise_id = :id
                    union
                    select f.id from franchise f join below b on f.parent_franchise_id = b.id where f.tenant_id = :t)
                select id from below order by id""", params(tenantId).addValue("id", franchiseId), String.class);
    }

    @Override
    public boolean setParent(String tenantId, String franchiseId, String parentFranchiseId) {
        return jdbc.update("update franchise set parent_franchise_id = :parent, updated_at = :now, version = version + 1 where id = :id and tenant_id = :t",
                params(tenantId).addValue("id", franchiseId).addValue("parent", parentFranchiseId)) > 0;
    }

    @Override
    public boolean removeAgent(String tenantId, String franchiseId, String memberId) {
        return jdbc.update("""
                update franchise_member set status = :removed, version = version + 1
                where id = :id and tenant_id = :t and franchise_id = :franchise and status = :memberActive and member_type = :type""",
                params(tenantId).addValue("id", memberId).addValue("franchise", franchiseId)
                        .addValue("removed", FranchiseConstants.MEMBER_REMOVED)) > 0;
    }

    @Override
    public Optional<FranchiseView> findForUpdate(String tenantId, String franchiseId) {
        // Locks only the franchise row, which is what serializes the adds to one franchise.
        jdbc.query("select id from franchise where id = :id and tenant_id = :t for update",
                tenant(tenantId).addValue("id", franchiseId), (rs, row) -> rs.getString(1));
        return find(tenantId, franchiseId);
    }

    @Override
    public List<FranchiseView> list(String tenantId, String ownerUserId) {
        if (ownerUserId == null) {
            return load(tenantId, SELECT_FRANCHISE + " order by f.code", params(tenantId));
        }
        return load(tenantId, SELECT_FRANCHISE + " and f.owner_user_id = :owner order by f.code",
                params(tenantId).addValue("owner", ownerUserId));
    }

    @Override
    public AgentView recordAgent(String tenantId, String franchiseId, String userId, String applicationCode, String roleCode,
                                 String name, String email, String phone) {
        String id = UUID.randomUUID().toString();
        try {
            jdbc.update("""
                    insert into franchise_member (id, tenant_id, franchise_id, user_id, member_type, application_code, role_code, status,
                                                  name, email, phone, onboarded_at, version)
                    values (:id, :t, :franchise, :user, :type, :app, :role, :memberActive, :name, :email, :phone, :now, 0)""",
                    params(tenantId).addValue("id", id).addValue("franchise", franchiseId).addValue("user", userId)
                            .addValue("app", applicationCode).addValue("role", roleCode).addValue("name", name).addValue("email", email)
                            .addValue("phone", phone).addValue("now", now(clock)));
        } catch (DuplicateKeyException e) {
            throw new FranchiseException(FranchiseException.Kind.CONFLICT,
                    "This person is already an agent of this franchise for " + applicationCode, e);
        }
        return new AgentView(id, userId, name, email, phone, applicationCode, roleCode);
    }

    @Override
    public AgentView reservePlace(String tenantId, String franchiseId, String applicationCode, String userId, String roleCode,
                                  String name, String email, String phone, Duration ttl) {
        String id = UUID.randomUUID().toString();
        String holder = userId != null ? userId : FranchiseConstants.PENDING_USER_PREFIX + id;
        jdbc.update("""
                delete from franchise_member
                where tenant_id = :t and franchise_id = :franchise and application_code = :app and member_type = :type
                  and status = :memberPending and reserved_until <= :now""",
                params(tenantId).addValue("franchise", franchiseId).addValue("app", applicationCode));
        try {
            jdbc.update("""
                    insert into franchise_member (id, tenant_id, franchise_id, user_id, member_type, application_code, role_code, status,
                                                  name, email, phone, onboarded_at, reserved_until, version)
                    values (:id, :t, :franchise, :user, :type, :app, :role, :memberPending, :name, :email, :phone, :now, :until, 0)""",
                    params(tenantId).addValue("id", id).addValue("franchise", franchiseId).addValue("user", holder)
                            .addValue("app", applicationCode).addValue("role", roleCode).addValue("name", name).addValue("email", email)
                            .addValue("phone", phone).addValue("until", Timestamp.from(clock.instant().plus(ttl))));
        } catch (DuplicateKeyException e) {
            throw new FranchiseException(FranchiseException.Kind.CONFLICT,
                    "This person is already an agent of this franchise for " + applicationCode, e);
        }
        return new AgentView(id, holder, name, email, phone, applicationCode, roleCode);
    }

    @Override
    public boolean confirmAgent(String tenantId, String memberId, String userId) {
        try {
            return jdbc.update("""
                    update franchise_member set status = :memberActive, user_id = :user, reserved_until = null, onboarded_at = :now,
                                                version = version + 1
                    where id = :id and tenant_id = :t and status = :memberPending and reserved_until > :now and member_type = :type""",
                    params(tenantId).addValue("id", memberId).addValue("user", userId)) > 0;
        } catch (DuplicateKeyException e) {
            throw new FranchiseException(FranchiseException.Kind.CONFLICT, "This person is already an agent of this franchise", e);
        }
    }

    @Override
    public boolean discardAgent(String tenantId, String memberId) {
        return jdbc.update("delete from franchise_member where id = :id and tenant_id = :t and member_type = :type",
                params(tenantId).addValue("id", memberId)) > 0;
    }

    @Override
    public List<AgentView> agents(String tenantId, String franchiseId, int limit) {
        return jdbc.query("""
                select m.id, m.user_id, m.name, m.email, m.phone, m.application_code, m.role_code
                from franchise_member m
                where m.tenant_id = :t and m.franchise_id = :franchise and m.status = :memberActive and m.member_type = :type
                order by m.name, m.id
                limit :limit""", params(tenantId).addValue("franchise", franchiseId).addValue("limit", limit),
                (rs, row) -> new AgentView(rs.getString("id"), rs.getString("user_id"), rs.getString("name"),
                        rs.getString("email"), rs.getString("phone"), rs.getString("application_code"), rs.getString("role_code")));
    }


    @Override
    public com.railcab.franchise.domain.Paging.Result<FranchiseModels.MemberRow> members(String tenantId, String franchiseId, String applicationCode,
                                                                                         com.railcab.franchise.domain.Paging.Query page) {
        MapSqlParameterSource params = params(tenantId).addValue("franchise", franchiseId).addValue("app", applicationCode == null ? "" : applicationCode)
                .addValue("size", page.size()).addValue("off", page.offset());
        String where = " from franchise_member m where m.tenant_id = :t and m.franchise_id = :franchise and m.status = :memberActive"
                + " and m.member_type = :type and (:app = '' or m.application_code = :app)";
        Long total = jdbc.queryForObject("select count(*)" + where, params, Long.class);
        List<FranchiseModels.MemberRow> items = jdbc.query("select m.id, m.user_id, m.name, m.email, m.phone, m.application_code, m.member_type, m.status,"
                + " m.role_code, m.onboarded_at" + where + " order by m.name, m.id limit :size offset :off", params,
                (rs, row) -> new FranchiseModels.MemberRow(rs.getString("id"), rs.getString("user_id"), rs.getString("name"), rs.getString("email"),
                        rs.getString("phone"), rs.getString("application_code"), rs.getString("member_type"), rs.getString("status"),
                        rs.getString("role_code"), rs.getTimestamp("onboarded_at").toInstant()));
        return new com.railcab.franchise.domain.Paging.Result<>(items, page.page(), page.size(), total == null ? 0 : total);
    }
    @Override
    public boolean hasAgent(String tenantId, String franchiseId, String applicationCode, String userId) {
        Integer count = jdbc.queryForObject("""
                select count(*) from franchise_member m
                where m.tenant_id = :t and m.franchise_id = :franchise and m.application_code = :app and m.user_id = :user
                  and m.status = :memberActive and m.member_type = :type""",
                params(tenantId).addValue("franchise", franchiseId).addValue("app", applicationCode).addValue("user", userId), Integer.class);
        return count != null && count > 0;
    }

    @Override
    public boolean wasPlacedIn(String tenantId, String franchiseId, String userId) {
        Integer count = jdbc.queryForObject("""
                select count(*) from franchise_member m
                where m.tenant_id = :t and m.franchise_id = :franchise and m.user_id = :user and m.status <> :memberPending
                  and m.member_type = :type""",
                params(tenantId).addValue("franchise", franchiseId).addValue("user", userId), Integer.class);
        return count != null && count > 0;
    }

    @Override
    public Optional<FranchiseView> findByCode(String tenantId, String code) {
        return load(tenantId, SELECT_FRANCHISE + " and upper(f.code) = upper(:code)", params(tenantId).addValue("code", code)).stream().findFirst();
    }

    @Override
    public boolean codeExists(String tenantId, String code) {
        Integer count = jdbc.queryForObject("select count(*) from franchise where tenant_id = :t and upper(code) = upper(:code)",
                tenant(tenantId).addValue("code", code), Integer.class);
        return count != null && count > 0;
    }

    @Override
    public int countCodesWithPrefix(String tenantId, String prefix) {
        Integer count = jdbc.queryForObject("select count(*) from franchise where tenant_id = :t and upper(code) like :prefix",
                tenant(tenantId).addValue("prefix", prefix.toUpperCase(Locale.ROOT) + "%"), Integer.class);
        return count == null ? 0 : count;
    }

    @Override
    public List<String> franchiseIdsOf(String tenantId, String userId) {
        return jdbc.queryForList("""
                select f.id from franchise f
                where f.tenant_id = :t and f.status = :active and f.owner_user_id = :user
                union
                select f.id from franchise_member m
                  join franchise f on f.id = m.franchise_id
                where m.tenant_id = :t and f.tenant_id = :t and f.status = :active and m.status = :memberActive and m.user_id = :user
                  and m.member_type = :type
                order by 1""", params(tenantId).addValue("user", userId), String.class);
    }

    @Override
    public List<ApplicationWithoutPlace> applicationsWithoutPlace(String tenantId, int limit) {
        return jdbc.query("""
                select f.id, f.code, f.status, fa.application_code from franchise_application fa
                  join franchise f on f.id = fa.franchise_id
                where fa.tenant_id = :t and f.tenant_id = :t and fa.location_id is null and f.status <> :closed
                order by upper(f.code), fa.application_code
                limit :limit""", tenant(tenantId).addValue("closed", FranchiseConstants.STATUS_CLOSED).addValue("limit", limit),
                (rs, row) -> new ApplicationWithoutPlace(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4)));
    }

    @Override
    public FranchiseRoleIds roleFranchiseIdsOf(String tenantId, String userId) {
        List<String> owned = jdbc.queryForList("""
                select f.id from franchise f
                where f.tenant_id = :t and f.status = :active and f.owner_user_id = :user
                order by 1""", params(tenantId).addValue("user", userId), String.class);
        List<String> agent = jdbc.queryForList("""
                select f.id from franchise_member m
                  join franchise f on f.id = m.franchise_id
                where m.tenant_id = :t and f.tenant_id = :t and f.status = :active and m.status = :memberActive
                  and m.member_type = :agentType and m.user_id = :user
                order by 1""", params(tenantId).addValue("user", userId).addValue("agentType", FranchiseConstants.MEMBER_TYPE_AGENT), String.class);
        return new FranchiseRoleIds(owned, agent);
    }

    @Override
    public List<String> applicationCodesInUse() {
        return jdbc.queryForList("""
                select distinct upper(fa.application_code) from franchise_application fa
                  join franchise f on f.id = fa.franchise_id and f.tenant_id = fa.tenant_id
                where f.status = :active
                order by 1""", new MapSqlParameterSource("active", FranchiseConstants.STATUS_ACTIVE), String.class);
    }

    /** The franchises the query returns, each with its applications (read in one more query, not one per franchise). */
    private List<FranchiseView> load(String tenantId, String sql, MapSqlParameterSource params) {
        Map<String, java.time.Instant> createdAt = new HashMap<>();
        List<String[]> rows = jdbc.query(sql, params, (rs, row) -> {
            java.sql.Timestamp created = hasColumn(rs, "created_at") ? rs.getTimestamp("created_at") : null;
            if (created != null) {
                createdAt.put(rs.getString("id"), created.toInstant());
            }
            return new String[] {rs.getString("id"), rs.getString("code"), rs.getString("owner_user_id"), rs.getString("status"),
                    rs.getString("onboarding_status")};
        });
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<String, List<ApplicationView>> byFranchise = new HashMap<>();
        jdbc.query(SELECT_APPLICATIONS, params(tenantId).addValue("ids", rows.stream().map(u -> u[0]).toList()), rs -> {
            byFranchise.computeIfAbsent(rs.getString("franchise_id"), k -> new ArrayList<>()).add(new ApplicationView(
                    rs.getString("application_code"), rs.getInt("agent_limit"), rs.getInt("agent_count"),
                    rs.getBigDecimal("fee"), rs.getString("currency"), rs.getString("location_id"), rs.getString("location_name")));
        });
        // The franchise has no name of its own: it is shown under its code.
        return rows.stream().map(u -> FranchiseView.of(u[0], u[1], u[1], u[2], u[3], byFranchise.getOrDefault(u[0], List.of()))
                .withCreatedAt(createdAt.get(u[0])).withOnboardingStatus(u[4])).toList();
    }

    /** True when the result set has the column (a query may choose not to select the opening time). */
    private static boolean hasColumn(java.sql.ResultSet rs, String column) throws java.sql.SQLException {
        java.sql.ResultSetMetaData meta = rs.getMetaData();
        for (int i = 1; i <= meta.getColumnCount(); i++) {
            if (column.equalsIgnoreCase(meta.getColumnLabel(i))) {
                return true;
            }
        }
        return false;
    }

    private MapSqlParameterSource params(String tenantId) {
        return tenant(tenantId).addValue("active", FranchiseConstants.STATUS_ACTIVE).addValue("now", now(clock))
                .addValue("memberPending", FranchiseConstants.MEMBER_PENDING)
                .addValue("memberActive", FranchiseConstants.MEMBER_ACTIVE).addValue("type", FranchiseConstants.MEMBER_TYPE_AGENT);
    }
}
