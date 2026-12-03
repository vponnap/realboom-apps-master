package com.railcab.searchsync.adapter.out.jdbc;

import com.railcab.searchsync.domain.job.SourceSpec;
import com.railcab.searchsync.domain.job.SyncConstants;
import com.railcab.searchsync.domain.rules.Identifiers;
import com.railcab.searchsync.domain.source.ReadRequest;
import com.railcab.searchsync.domain.source.SourceCursor;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Builds the SQL of a keyset (seek) page. Never OFFSET: each page is "rows strictly after the last one, in key order",
 * limited by the driver's max-rows, so the cost of a page does not grow with its position.
 *
 * <p>Injection safety: table and column names are checked as plain identifiers, an operator-written query or filter is
 * checked as a single read-only fragment ({@link Identifiers}), and every dynamic value (tenant, range, cursor, keys) is a
 * bound parameter. Nothing a caller passes at run time is concatenated into the text.
 */
final class KeysetSql {

    /** A statement and the values to bind to its {@code ?} markers, in order. */
    record Statement(String sql, List<Object> parameters) {
    }

    private KeysetSql() {
    }

    /** The statement that reads one page of a request after a cursor. */
    static Statement page(SourceSpec spec, ReadRequest request, SourceCursor after) {
        List<String> conditions = new ArrayList<>();
        List<Object> parameters = new ArrayList<>();
        String key = Identifiers.sqlColumn(spec.key(), SyncConstants.FIELD_SOURCE_KEY);
        if (spec.where() != null && !spec.where().isBlank()) {
            conditions.add("(" + Identifiers.whereFragment(spec.where(), SyncConstants.FIELD_SOURCE_WHERE) + ")");
        }
        if (request.tenant() != null) {
            conditions.add(Identifiers.sqlColumn(spec.tenant(), SyncConstants.FIELD_SOURCE_TENANT) + " = ?");
            parameters.add(request.tenant());
        }
        String updated = null;
        if (request.orderByUpdated()) {
            updated = Identifiers.sqlColumn(spec.updatedAt(), SyncConstants.FIELD_SOURCE_UPDATED_AT);
            if (request.from() != null) {
                conditions.add(updated + " >= ?");
                parameters.add(request.from());
            }
            if (request.to() != null) {
                conditions.add(updated + " < ?");
                parameters.add(request.to());
            }
            if (request.from() == null && request.to() == null) {
                conditions.add(updated + " IS NOT NULL");
            }
        }
        if (after != null) {
            if (updated != null && after.updatedAt() != null) {
                conditions.add("(" + updated + " > ? OR (" + updated + " = ? AND " + key + " > ?))");
                parameters.add(after.updatedAt());
                parameters.add(after.updatedAt());
            } else {
                conditions.add(key + " > ?");
            }
            parameters.add(after.key());
        }
        String order = updated != null ? updated + ", " + key : key;
        String sql = from(spec) + (conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions)) + " ORDER BY " + order;
        return new Statement(sql, parameters);
    }

    /** The statement that finds which of the given keys exist (one {@code ?} per key). */
    static Statement lookup(SourceSpec spec, List<?> keys) {
        String key = Identifiers.sqlColumn(spec.key(), SyncConstants.FIELD_SOURCE_KEY);
        List<String> conditions = new ArrayList<>();
        conditions.add(key + " IN (" + "?,".repeat(keys.size()).replaceAll(",$", "") + ")");
        if (spec.where() != null && !spec.where().isBlank()) {
            conditions.add("(" + Identifiers.whereFragment(spec.where(), SyncConstants.FIELD_SOURCE_WHERE) + ")");
        }
        String base = spec.usesQuery()
                ? "SELECT " + key + " FROM (" + Identifiers.selectStatement(spec.query(), SyncConstants.FIELD_SOURCE_QUERY) + ") " + JdbcConstants.SUBQUERY_ALIAS
                : "SELECT " + key + " FROM " + Identifiers.sqlIdentifier(spec.entity(), SyncConstants.FIELD_SOURCE_ENTITY);
        return new Statement(base + " WHERE " + String.join(" AND ", conditions), new ArrayList<>(keys));
    }

    /** A statement returning no rows, used to read the key column's type. */
    static String probe(SourceSpec spec) {
        String key = Identifiers.sqlColumn(spec.key(), SyncConstants.FIELD_SOURCE_KEY);
        String base = spec.usesQuery()
                ? "SELECT " + key + " FROM (" + Identifiers.selectStatement(spec.query(), SyncConstants.FIELD_SOURCE_QUERY) + ") " + JdbcConstants.SUBQUERY_ALIAS
                : "SELECT " + key + " FROM " + Identifiers.sqlIdentifier(spec.entity(), SyncConstants.FIELD_SOURCE_ENTITY);
        return base + " WHERE 1 = 0";
    }

    private static String from(SourceSpec spec) {
        if (spec.usesQuery()) {
            return "SELECT * FROM (" + Identifiers.selectStatement(spec.query(), SyncConstants.FIELD_SOURCE_QUERY) + ") " + JdbcConstants.SUBQUERY_ALIAS;
        }
        return "SELECT " + columns(spec) + " FROM " + Identifiers.sqlIdentifier(spec.entity(), SyncConstants.FIELD_SOURCE_ENTITY);
    }

    private static String columns(SourceSpec spec) {
        if (spec.columns().isEmpty()) {
            return "*";
        }
        Set<String> columns = new LinkedHashSet<>();
        spec.columns().forEach(column -> columns.add(Identifiers.sqlColumn(column, SyncConstants.FIELD_SOURCE_COLUMNS)));
        columns.add(Identifiers.sqlColumn(spec.key(), SyncConstants.FIELD_SOURCE_KEY));
        if (spec.tenant() != null) {
            columns.add(Identifiers.sqlColumn(spec.tenant(), SyncConstants.FIELD_SOURCE_TENANT));
        }
        if (spec.updatedAt() != null) {
            columns.add(Identifiers.sqlColumn(spec.updatedAt(), SyncConstants.FIELD_SOURCE_UPDATED_AT));
        }
        return String.join(", ", columns);
    }
}
