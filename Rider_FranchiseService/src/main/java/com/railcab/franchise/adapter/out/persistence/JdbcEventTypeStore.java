package com.railcab.franchise.adapter.out.persistence;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.railcab.franchise.domain.eventtype.EventType;
import com.railcab.franchise.domain.eventtype.EventTypeConstants;
import com.railcab.franchise.domain.eventtype.EventTypeStore;

/**
 * {@link EventTypeStore} on {@code event_type} (V26). Shared rows have no tenant; an organization's rows are only read and written
 * with its own id. The catalog is small (one row per code), so the reads are not paged.
 */
@Repository
class JdbcEventTypeStore implements EventTypeStore {

    private static final String COLUMNS = "id, tenant_id, code, application_code, description, location_based, active, version";

    private static final RowMapper<EventType> ROW = (rs, n) -> new EventType(rs.getString("id"), rs.getString("tenant_id"),
            rs.getString("code"), rs.getString("application_code"), rs.getString("description"), rs.getBoolean("location_based"),
            rs.getBoolean("active"), rs.getLong("version"));

    private final NamedParameterJdbcTemplate jdbc;

    JdbcEventTypeStore(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<EventType> visibleTo(String tenantId) {
        return jdbc.query("select " + COLUMNS + " from event_type where tenant_id = :t"
                        + " or (tenant_id is null and :t = :defaultTenant) order by code",
                new MapSqlParameterSource("t", tenantId).addValue("defaultTenant", EventTypeConstants.DEFAULT_TENANT_ID), ROW);
    }

    @Override
    public List<EventType> shared() {
        return jdbc.query("select " + COLUMNS + " from event_type where tenant_id is null order by code", new MapSqlParameterSource(), ROW);
    }

    @Override
    public Optional<EventType> findOwn(String tenantId, String code) {
        return jdbc.query("select " + COLUMNS + " from event_type where tenant_id = :t and code = :code",
                new MapSqlParameterSource("t", tenantId).addValue("code", code), ROW).stream().findFirst();
    }

    @Override
    public Optional<EventType> findShared(String code) {
        return jdbc.query("select " + COLUMNS + " from event_type where tenant_id is null and code = :code",
                new MapSqlParameterSource("code", code), ROW).stream().findFirst();
    }

    @Override
    public boolean insert(EventType e, String actorUserId, Instant at) {
        try {
            jdbc.update("""
                    insert into event_type (id, tenant_id, code, application_code, description, location_based, active, version,
                                            created_by, created_at, updated_by, updated_at)
                    values (:id, :t, :code, :app, :description, :locationBased, :active, :version, :actor, :at, :actor, :at)
                    """, params(e).addValue("version", e.version()).addValue("actor", actorUserId).addValue("at", Timestamp.from(at)));
            return true;
        } catch (DuplicateKeyException duplicate) {
            return false;
        }
    }

    @Override
    public boolean update(EventType e, long expectedVersion, String actorUserId, Instant at) {
        return jdbc.update("""
                update event_type set description = :description, location_based = :locationBased, active = :active,
                       version = version + 1, updated_by = :actor, updated_at = :at
                where tenant_id = :t and code = :code and version = :expected
                """, params(e).addValue("expected", expectedVersion).addValue("actor", actorUserId).addValue("at", Timestamp.from(at))) == 1;
    }

    private static MapSqlParameterSource params(EventType e) {
        return new MapSqlParameterSource("id", e.id()).addValue("t", e.tenantId()).addValue("code", e.code())
                .addValue("app", e.applicationCode()).addValue("description", e.description())
                .addValue("locationBased", e.locationBased()).addValue("active", e.active());
    }
}
