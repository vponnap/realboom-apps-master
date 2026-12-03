package com.railcab.franchise.adapter.out.persistence;

import static com.railcab.franchise.adapter.out.persistence.SqlParams.now;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.location.Location;
import com.railcab.franchise.domain.location.LocationConstants;
import com.railcab.franchise.domain.location.LocationFilter;
import com.railcab.franchise.domain.location.LocationRef;
import com.railcab.franchise.domain.location.LocationRules;
import com.railcab.franchise.domain.location.LocationStore;
import com.railcab.franchise.domain.location.LocationType;

/**
 * The shared places in {@code location}. There is deliberately no organization column and no organization filter: places are
 * platform-wide reference data. Only {@link #usedByPlans} looks at plans, and it answers yes or no without saying whose.
 */
@Repository
class JdbcLocationStore implements LocationStore {

    private static final String KEY_TAKEN = "A place with this country, type and code already exists";
    private static final int KEY_CHUNK = 500;

    /** The place with its parent and up to three ancestors above it (the deepest chain has four places). */
    private static final String FROM = """
            from location l
            left join location p on p.id = l.parent_id
            left join location g on g.id = p.parent_id
            left join location h on h.id = g.parent_id""";

    private static final String COLUMNS = """
            l.id, l.country_code, l.type, l.code, l.name, l.active, l.sort_order, l.version, l.created_at, l.updated_at,
            p.id as p_id, p.type as p_type, p.code as p_code, p.name as p_name""";

    private static final String USABLE = " and l.active and coalesce(p.active, true) and coalesce(g.active, true) and coalesce(h.active, true)";

    private static final RowMapper<Location> LOCATION = (rs, row) -> {
        String parentId = rs.getString("p_id");
        LocationRef parent = parentId == null ? null
                : new LocationRef(parentId, LocationType.valueOf(rs.getString("p_type")), rs.getString("p_code"), rs.getString("p_name"));
        return new Location(rs.getString("id"), rs.getString("country_code"), LocationType.valueOf(rs.getString("type")), rs.getString("code"),
                rs.getString("name"), parent, rs.getBoolean("active"), rs.getInt("sort_order"), rs.getLong("version"),
                instant(rs.getTimestamp("created_at")), instant(rs.getTimestamp("updated_at")));
    };

    private final NamedParameterJdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final Clock clock;

    JdbcLocationStore(NamedParameterJdbcTemplate jdbc, TransactionTemplate transaction, Clock clock) {
        this.jdbc = jdbc;
        this.transaction = transaction;
        this.clock = clock;
    }

    @Override
    public Optional<Location> find(String id) {
        return jdbc.query("select " + COLUMNS + " " + FROM + " where l.id = :id", new MapSqlParameterSource("id", id), LOCATION)
                .stream().findFirst();
    }

    @Override
    public Optional<Location> findByKey(Key key) {
        return Optional.ofNullable(findByKeys(List.of(key)).get(key));
    }

    @Override
    public Map<Key, Location> findByKeys(Collection<Key> keys) {
        Map<Key, Location> found = new LinkedHashMap<>();
        List<Key> all = new ArrayList<>(keys);
        for (int from = 0; from < all.size(); from += KEY_CHUNK) {
            List<Object[]> tuples = all.subList(from, Math.min(from + KEY_CHUNK, all.size())).stream()
                    .map(k -> new Object[]{k.countryCode(), k.type().name(), k.code()}).toList();
            for (Location location : jdbc.query("select " + COLUMNS + " " + FROM + " where (l.country_code, l.type, l.code) in (:keys)",
                    new MapSqlParameterSource("keys", tuples), LOCATION)) {
                found.put(new Key(location.countryCode(), location.type(), location.code()), location);
            }
        }
        return found;
    }

    @Override
    public Paging.Result<Location> search(LocationFilter filter, Paging.Query page) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        StringBuilder where = new StringBuilder(" where true");
        if (filter.countryCode() != null) {
            where.append(" and l.country_code = :country");
            params.addValue("country", filter.countryCode());
        }
        if (filter.type() != null) {
            where.append(" and l.type = :type");
            params.addValue("type", filter.type().name());
        }
        if (filter.level() != null) {
            where.append(" and l.type in (:levelTypes)");
            params.addValue("levelTypes", java.util.Arrays.stream(LocationType.values()).filter(t -> t.level() == filter.level())
                    .map(Enum::name).toList());
        }
        if (filter.parentId() != null) {
            where.append(" and l.parent_id = :parent");
            params.addValue("parent", filter.parentId());
        }
        if (filter.active() != null) {
            where.append(filter.active() ? " and l.active" : " and not l.active");
        }
        if (filter.usable()) {
            where.append(USABLE);
        }
        if (filter.text() != null && !filter.text().isBlank()) {
            where.append(" and (lower(l.name) like :q escape '!' or lower(l.code) like :q escape '!')");
            params.addValue("q", "%" + SqlParams.likeEscaped(filter.text().trim().toLowerCase(java.util.Locale.ROOT)) + "%");
        }
        Long total = jdbc.queryForObject("select count(*) " + FROM + where, params, Long.class);
        List<Location> items = jdbc.query("select " + COLUMNS + " " + FROM + where + " order by l.sort_order, l.name, l.id limit :size offset :off",
                params.addValue("size", page.size()).addValue("off", page.offset()), LOCATION);
        return new Paging.Result<>(items, page.page(), page.size(), total == null ? 0 : total);
    }

    @Override
    public Optional<Location> findSameName(String countryCode, LocationType type, String parentId, String name, String excludeId) {
        MapSqlParameterSource params = new MapSqlParameterSource("country", countryCode).addValue("type", type.name())
                .addValue("name", LocationRules.nameKey(name)).addValue("exclude", excludeId);
        String parent = parentId == null ? " and l.parent_id is null" : " and l.parent_id = :parent";
        if (parentId != null) {
            params.addValue("parent", parentId);
        }
        return jdbc.query("select " + COLUMNS + " " + FROM + " where l.country_code = :country and l.type = :type"
                + " and lower(btrim(l.name)) = :name" + parent + " and (cast(:exclude as varchar) is null or l.id <> :exclude)"
                + " order by l.code, l.id limit 1", params, LOCATION).stream().findFirst();
    }

    @Override
    public Location insert(Location location) {
        String id = UUID.randomUUID().toString();
        try {
            jdbc.update("""
                    insert into location (id, country_code, type, code, name, parent_id, active, sort_order, version, created_at, updated_at)
                    values (:id, :country, :type, :code, :name, :parent, :active, :sort, 0, :now, :now)""",
                    new MapSqlParameterSource("id", id).addValue("country", location.countryCode()).addValue("type", location.type().name())
                            .addValue("code", location.code()).addValue("name", location.name()).addValue("parent", location.parentId())
                            .addValue("active", location.active()).addValue("sort", location.sortOrder()).addValue("now", now(clock)));
        } catch (DuplicateKeyException e) {
            throw new FranchiseException(FranchiseException.Kind.CONFLICT, KEY_TAKEN, e);
        }
        return find(id).orElseThrow();
    }

    @Override
    public Location update(Location location, long expectedVersion) {
        int updated;
        try {
            updated = jdbc.update("""
                    update location set code = :code, name = :name, parent_id = :parent, active = :active, sort_order = :sort,
                           version = version + 1, updated_at = :now
                    where id = :id and version = :expected""",
                    new MapSqlParameterSource("id", location.id()).addValue("code", location.code()).addValue("name", location.name())
                            .addValue("parent", location.parentId()).addValue("active", location.active())
                            .addValue("sort", location.sortOrder()).addValue("expected", expectedVersion).addValue("now", now(clock)));
        } catch (DuplicateKeyException e) {
            throw new FranchiseException(FranchiseException.Kind.CONFLICT, KEY_TAKEN, e);
        }
        if (updated == 0) {
            throw find(location.id()).isPresent()
                    ? FranchiseException.conflict("The location was changed by someone else; reload it and try again")
                    : FranchiseException.notFound("Location not found: " + location.id());
        }
        return find(location.id()).orElseThrow();
    }

    @Override
    public Map<String, List<Location>> chains(Collection<String> ids) {
        Map<String, List<Location>> chains = new LinkedHashMap<>();
        if (ids.isEmpty()) {
            return chains;
        }
        jdbc.query("""
                with recursive up(root_id, depth, id, country_code, type, code, name, parent_id, active) as (
                    select l.id, 0, l.id, l.country_code, l.type, l.code, l.name, l.parent_id, l.active from location l where l.id in (:ids)
                    union all
                    select u.root_id, u.depth + 1, p.id, p.country_code, p.type, p.code, p.name, p.parent_id, p.active
                    from up u join location p on p.id = u.parent_id where u.depth < :max)
                select root_id, id, country_code, type, code, name, parent_id, active from up order by root_id, depth""",
                new MapSqlParameterSource("ids", ids).addValue("max", LocationConstants.MAX_DEPTH), rs -> {
                    chains.computeIfAbsent(rs.getString("root_id"), k -> new ArrayList<>()).add(new Location(rs.getString("id"),
                            rs.getString("country_code"), LocationType.valueOf(rs.getString("type")), rs.getString("code"),
                            rs.getString("name"), null, rs.getBoolean("active"), 0, 0, null, null));
                });
        return chains;
    }

    @Override
    public boolean usedByPlans(String id) {
        Boolean used = jdbc.queryForObject("select exists (select 1 from franchise_plan where location_id = :id or scope_location_id = :id)",
                new MapSqlParameterSource("id", id), Boolean.class);
        return Boolean.TRUE.equals(used);
    }

    @Override
    public boolean usable(String id) {
        return !jdbc.queryForList("select 1 " + FROM + " where l.id = :id" + USABLE, new MapSqlParameterSource("id", id)).isEmpty();
    }

    @Override
    public <T> T inTransaction(Supplier<T> work) {
        return transaction.execute(status -> work.get());
    }

    private static java.time.Instant instant(Timestamp value) {
        return value == null ? null : value.toInstant();
    }
}
