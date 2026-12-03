package com.railcab.franchise.adapter.out.persistence;

import static com.railcab.franchise.adapter.out.persistence.SqlParams.tenant;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.location.LocationType;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.domain.rule.ScopeFilter;
import com.railcab.franchise.domain.rule.ScopeLevel;

/**
 * SQL the scoped money-rule tables share (fee schedule, commission plan, referral plan, payout rule): the scope columns, the
 * overlap check, the next version of a scope, the list filter and the lock that makes "check for overlap, then insert" safe
 * when two administrators save at once. Table and column names passed in are the stores' own constants, never user input.
 */
final class ScopedRuleSql {

    /** Matches the scope columns against the {@code :level, :franchise, :city, :vertical, :plan} parameters. */
    static final String SCOPE_MATCH = "scope_level = :level and franchise_id = :franchise and city_code = :city and vertical = :vertical and plan_code = :plan";

    /** As {@link #SCOPE_MATCH} for a table that also has the place-type scope columns (commission plans). */
    static final String PLACE_SCOPE_MATCH = SCOPE_MATCH + " and place_type = :placeType and country_code = :country and event_type = :eventType";

    /** Stable order of every rule list: by scope, newest version first. */
    static final String RULE_ORDER = "scope_level, franchise_id, city_code, vertical, plan_code, %s desc, id";

    private ScopedRuleSql() {
    }

    /** Organization and scope parameters. */
    static MapSqlParameterSource scope(String tenantId, RuleScope scope) {
        return tenant(tenantId).addValue("level", scope.level().name()).addValue("franchise", scope.franchiseId())
                .addValue("city", scope.cityCode()).addValue("vertical", scope.vertical())
                .addValue("placeType", scope.placeType() == null ? "" : scope.placeType().name()).addValue("country", scope.countryCode())
                .addValue("plan", scope.planCode()).addValue("eventType", scope.eventType());
    }

    /** As {@link #readScope} for a table with the place-type scope columns. */
    static RuleScope readPlaceScope(ResultSet rs) throws SQLException {
        return new RuleScope(ScopeLevel.valueOf(rs.getString("scope_level")), rs.getString("franchise_id"), rs.getString("city_code"),
                rs.getString("vertical"), LocationType.parse(rs.getString("place_type")).orElse(null), rs.getString("country_code"),
                rs.getString("plan_code"), rs.getString("event_type"));
    }

    static RuleScope readScope(ResultSet rs) throws SQLException {
        return new RuleScope(ScopeLevel.valueOf(rs.getString("scope_level")), rs.getString("franchise_id"), rs.getString("city_code"),
                rs.getString("vertical"), null, null, rs.getString("plan_code"));
    }

    static Date sql(LocalDate day) {
        return day == null ? null : Date.valueOf(day);
    }

    static LocalDate local(Date day) {
        return day == null ? null : day.toLocalDate();
    }

    /** Takes a lock until the transaction ends, one per organization, table and scope. Call inside a transaction. */
    static void lock(NamedParameterJdbcTemplate jdbc, String table, String tenantId, RuleScope scope) {
        String key = table + '|' + tenantId + '|' + scope.level() + '|' + scope.franchiseId() + '|' + scope.cityCode() + '|' + scope.vertical()
                + (scope.placeType() == null ? "" : '|' + scope.placeType().name() + '|' + scope.countryCode())
                + (scope.planCode().isEmpty() ? "" : "|plan|" + scope.planCode())
                + (scope.eventType().isEmpty() ? "" : "|event|" + scope.eventType());
        jdbc.queryForObject("select pg_advisory_xact_lock(hashtext(:key))::text", new MapSqlParameterSource("key", key), String.class);
    }

    /** True when another row of the same scope is in force on some day of the period. */
    static boolean overlaps(NamedParameterJdbcTemplate jdbc, String table, String tenantId, RuleScope scope, LocalDate from, LocalDate to,
                            String exceptId) {
        return overlaps(jdbc, table, SCOPE_MATCH, tenantId, scope, from, to, exceptId);
    }

    /** As {@link #overlaps(NamedParameterJdbcTemplate, String, String, RuleScope, LocalDate, LocalDate, String)} with the scope match of the table. */
    static boolean overlaps(NamedParameterJdbcTemplate jdbc, String table, String match, String tenantId, RuleScope scope, LocalDate from,
                            LocalDate to, String exceptId) {
        Integer count = jdbc.queryForObject("select count(*) from " + table + " where tenant_id = :t and " + match
                + " and id <> :except and effective_from <= coalesce(cast(:to as date), date '9999-12-31')"
                + " and (effective_to is null or effective_to >= cast(:from as date))",
                scope(tenantId, scope).addValue("except", exceptId == null ? "" : exceptId).addValue("from", sql(from)).addValue("to", sql(to)),
                Integer.class);
        return count != null && count > 0;
    }

    /** The conflict an overlapping period is answered with. */
    static FranchiseException overlapError() {
        return FranchiseException.conflict("Another rule of the same scope is already in force during part of this period");
    }

    /** One more than the highest version of the scope (1 for the first). */
    static int nextVersion(NamedParameterJdbcTemplate jdbc, String table, String versionColumn, String tenantId, RuleScope scope) {
        return nextVersion(jdbc, table, SCOPE_MATCH, versionColumn, tenantId, scope);
    }

    /** As {@link #nextVersion(NamedParameterJdbcTemplate, String, String, String, RuleScope)} with the scope match of the table. */
    static int nextVersion(NamedParameterJdbcTemplate jdbc, String table, String match, String versionColumn, String tenantId, RuleScope scope) {
        Integer max = jdbc.queryForObject("select coalesce(max(" + versionColumn + "), 0) from " + table + " where tenant_id = :t and " + match,
                scope(tenantId, scope), Integer.class);
        return (max == null ? 0 : max) + 1;
    }

    /** Appends the conditions of a list filter to {@code sql} (which already has a where clause) and fills their parameters. */
    static String filter(ScopeFilter filter, MapSqlParameterSource params) {
        StringBuilder sql = new StringBuilder();
        if (filter == null) {
            return "";
        }
        if (filter.level() != null) {
            sql.append(" and scope_level = :fLevel");
            params.addValue("fLevel", filter.level().name());
        }
        if (filter.franchiseId() != null && !filter.franchiseId().isBlank()) {
            sql.append(" and franchise_id = :fFranchise");
            params.addValue("fFranchise", filter.franchiseId().trim());
        }
        if (filter.cityCode() != null && !filter.cityCode().isBlank()) {
            sql.append(" and city_code = :fCity");
            params.addValue("fCity", filter.cityCode().trim().toUpperCase(java.util.Locale.ROOT));
        }
        if (filter.vertical() != null && !filter.vertical().isBlank()) {
            sql.append(" and vertical = :fVertical");
            params.addValue("fVertical", filter.vertical().trim().toUpperCase(java.util.Locale.ROOT));
        }
        if (filter.activeOn() != null) {
            sql.append(" and effective_from <= :fOn and (effective_to is null or effective_to >= :fOn)");
            params.addValue("fOn", sql(filter.activeOn()));
        }
        return sql.toString();
    }
}
