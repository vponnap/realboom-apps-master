package com.railcab.reports.datasources.postgres.query;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Component;

import com.railcab.reports.constants.EnumHelper;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.datasources.postgres.PostgresConstants;
import com.railcab.reports.setup.reportsconfig.model.JoinConfig;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;

import lombok.RequiredArgsConstructor;

/**
 * Assembles the full {@code SELECT} / {@code COUNT} statements for a report from its {@link ReportSpec}: projection,
 * joins, user filters, the reporting-period window and the merchant restriction.
 */
@Component
@RequiredArgsConstructor
public class PostgresReportQueryAssembler {

    private final PostgresQueryBuilderEngine filterEngine;

    /** {@code SELECT <columns> FROM <table> [joins] [WHERE ...] LIMIT n}. */
    public PostgresStatement buildSelect(String schema, String table, ReportSpec spec, String merchantId, int limit) {
        boolean joined = hasJoins(spec);
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder(ReportsConstants.SQL_SELECT).append(projection(spec, table, joined));
        sql.append(ReportsConstants.SQL_FROM).append(fromClause(schema, table, joined));
        if (joined) {
            sql.append(buildJoins(schema, table, spec, params));
        }
        PostgresStatement where = buildWhere(table, spec, merchantId, joined);
        sql.append(where.isEmpty() ? "" : " " + where.sql());
        params.addAll(where.params());
        sql.append(ReportsConstants.SQL_LIMIT).append(limit);
        return new PostgresStatement(sql.toString(), params);
    }

    /** {@code SELECT COUNT(1) AS cnt FROM <table> [joins] [WHERE ...]}, with the same filters as the select. */
    public PostgresStatement buildCount(String schema, String table, ReportSpec spec, String merchantId) {
        boolean joined = hasJoins(spec);
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder(ReportsConstants.SQL_SELECT)
                .append("COUNT(1) AS ").append(PostgresConstants.COUNT_ALIAS)
                .append(ReportsConstants.SQL_FROM).append(fromClause(schema, table, joined));
        if (joined) {
            sql.append(buildJoins(schema, table, spec, params));
        }
        PostgresStatement where = buildWhere(table, spec, merchantId, joined);
        sql.append(where.isEmpty() ? "" : " " + where.sql());
        params.addAll(where.params());
        return new PostgresStatement(sql.toString(), params);
    }

    // ---------------------------------------------------------------- projection

    private String projection(ReportSpec spec, String table, boolean joined) {
        Map<String, String> columns = resolveColumns(spec, table);
        if (columns.isEmpty()) {
            return joined ? PostgresIdentifiers.quote(table) + ".*" : "*";
        }
        List<String> projections = new ArrayList<>();
        for (String key : columns.keySet()) {
            projections.add(projectColumn(spec, table, key, joined));
        }
        return String.join(",", projections);
    }

    private String projectColumn(ReportSpec spec, String table, String key, boolean joined) {
        String label = key.replace(".", "_");
        if (joined && key.contains(".")) {
            String[] parts = key.split("\\.", 2);
            String owner = resolveJoinOwner(spec, parts[0]);
            if (owner != null) {
                return PostgresIdentifiers.quote(owner) + "." + PostgresIdentifiers.quote(parts[1]) + " AS "
                        + PostgresIdentifiers.quote(label);
            }
        }
        String source = joined ? PostgresIdentifiers.quote(table) + "." + PostgresIdentifiers.quote(label)
                : PostgresIdentifiers.quote(label);
        return source + " AS " + PostgresIdentifiers.quote(label);
    }

    /** The join alias that a dotted column prefix refers to, or {@code null} when it is not a join. */
    private String resolveJoinOwner(ReportSpec spec, String prefix) {
        for (JoinConfig join : spec.getJoins()) {
            String alias = joinAlias(join);
            if (prefix.equals(join.getFromCollection()) || prefix.equals(alias)) {
                return alias;
            }
        }
        return null;
    }

    private Map<String, String> resolveColumns(ReportSpec spec, String table) {
        Map<String, String> columns = new LinkedHashMap<>();
        if (spec == null) {
            return columns;
        }
        Map<String, String> custom = spec.isMultiCollection() && spec.getMultiCollectionCustomizedHeaderColumns() != null
                ? spec.getMultiCollectionCustomizedHeaderColumns().get(table)
                : spec.getCustomizedHeaderColumns();
        if (custom != null && !custom.isEmpty()) {
            custom.forEach((field, alias) -> {
                if (field != null && !field.isBlank()) {
                    columns.put(field, alias);
                }
            });
            return columns;
        }
        List<String> plain = spec.isMultiCollection() && spec.getMultiCollectionHeaderColumns() != null
                && spec.getMultiCollectionHeaderColumns().get(table) != null
                        ? new ArrayList<>(spec.getMultiCollectionHeaderColumns().get(table).keySet())
                        : spec.getHeaderColumns();
        if (plain != null) {
            for (String field : plain) {
                if (field != null && !field.isBlank()) {
                    columns.put(field, field);
                }
            }
        }
        return columns;
    }

    // ---------------------------------------------------------------- from / joins

    private String fromClause(String schema, String table, boolean joined) {
        String qualified = PostgresIdentifiers.qualifiedTable(schema, table);
        return joined ? qualified + " " + PostgresIdentifiers.quote(table) : qualified;
    }

    private String buildJoins(String schema, String table, ReportSpec spec, List<Object> params) {
        StringBuilder joins = new StringBuilder();
        for (JoinConfig join : spec.getJoins()) {
            String alias = joinAlias(join);
            joins.append(join.getJoinType() == EnumHelper.JoinType.INNER ? " INNER JOIN " : " LEFT JOIN ")
                    .append(PostgresIdentifiers.qualifiedTable(schema, join.getFromCollection())).append(" ")
                    .append(PostgresIdentifiers.quote(alias)).append(" ON ")
                    .append(PostgresIdentifiers.quote(table)).append(".")
                    .append(PostgresIdentifiers.quote(join.getLocalField())).append(" = ")
                    .append(PostgresIdentifiers.quote(alias)).append(".")
                    .append(PostgresIdentifiers.quote(join.getForeignField()));
            if (join.getJoinDateField() != null && !join.getJoinDateField().isBlank()
                    && !hasDateFieldOverride(spec, table)) {
                PostgresStatement window = periodWindow(
                        PostgresIdentifiers.quote(alias) + "." + PostgresIdentifiers.quote(join.getJoinDateField()),
                        spec);
                if (!window.isEmpty()) {
                    joins.append(" AND ").append(window.sql());
                    params.addAll(window.params());
                }
            }
        }
        return joins.toString();
    }

    private String joinAlias(JoinConfig join) {
        return join.getAlias() == null || join.getAlias().isBlank() ? join.getFromCollection() : join.getAlias();
    }

    private boolean hasJoins(ReportSpec spec) {
        return spec != null && spec.getJoins() != null && !spec.getJoins().isEmpty();
    }

    // ---------------------------------------------------------------- where

    private PostgresStatement buildWhere(String table, ReportSpec spec, String merchantId, boolean joined) {
        if (spec == null) {
            return PostgresStatement.EMPTY;
        }
        List<String> conditions = new ArrayList<>();
        List<Object> params = new ArrayList<>();

        if (!hasDateFieldOverride(spec, table)) {
            String dateField = resolveDateField(spec, table);
            if (dateField != null) {
                PostgresStatement window = periodWindow(qualify(table, dateField, joined), spec);
                if (!window.isEmpty()) {
                    conditions.add("(" + window.sql() + ")");
                    params.addAll(window.params());
                }
            }
        }

        PostgresStatement filters = filterEngine.buildWhereClause(spec.getFilters());
        if (!filters.isEmpty()) {
            conditions.add(filters.sql().substring(ReportsConstants.SQL_WHERE.length()).trim());
            params.addAll(filters.params());
        }

        if (spec.isMerchantSpecific()) {
            if (merchantId == null || merchantId.isBlank()) {
                throw new IllegalArgumentException(PostgresConstants.MSG_MERCHANT_REQUIRED);
            }
            conditions.add(qualify(table, PostgresConstants.MERCHANT_COLUMN, joined) + " = ?");
            params.add(merchantId.trim());
        }

        if (conditions.isEmpty()) {
            return PostgresStatement.EMPTY;
        }
        return new PostgresStatement(ReportsConstants.SQL_WHERE + " " + String.join(" AND ", conditions), params);
    }

    private String qualify(String table, String column, boolean joined) {
        return joined ? PostgresIdentifiers.quote(table) + "." + PostgresIdentifiers.quote(column)
                : PostgresIdentifiers.quote(column);
    }

    private String resolveDateField(ReportSpec spec, String table) {
        if (spec.isMultiCollection() && spec.getMultiCollectionDateFieldName() != null) {
            String perTable = spec.getMultiCollectionDateFieldName().get(table);
            if (perTable != null && !perTable.isBlank()) {
                return perTable;
            }
        }
        String field = spec.getDateFieldName();
        return field == null || field.isBlank() ? null : field;
    }

    /**
     * A user filter on the report's date column replaces the automatic reporting-period window (same rule as the
     * Dremio source).
     */
    private boolean hasDateFieldOverride(ReportSpec spec, String table) {
        if (spec == null || spec.getFilters() == null || spec.getFilters().isEmpty()) {
            return false;
        }
        String dateField = resolveDateField(spec, table);
        if (dateField == null) {
            return false;
        }
        return spec.getFilters().stream().filter(Objects::nonNull).map(f -> f.getFieldName())
                .filter(Objects::nonNull).anyMatch(name -> normalize(name).equals(normalize(dateField)));
    }

    private String normalize(String fieldName) {
        return fieldName.replace("\"", "").trim();
    }

    /**
     * The reporting period for {@code field}: an explicit execution date range when the run has one (inclusive of the
     * last day), otherwise the previous day / week / month for DAILY / WEEKLY / MONTHLY reports.
     */
    private PostgresStatement periodWindow(String field, ReportSpec spec) {
        if (spec.hasExecutionDateRange()) {
            LocalDate from = spec.getExecutionFromDate();
            LocalDate to = spec.getExecutionToDate();
            if (from.isAfter(to)) {
                throw new IllegalArgumentException("execution fromDate must be on or before execution toDate");
            }
            return new PostgresStatement(field + " >= ? AND " + field + " < ?",
                    List.of(from.atStartOfDay(), to.plusDays(1).atStartOfDay()));
        }
        if (spec.getReportFrequency() == null) {
            return PostgresStatement.EMPTY;
        }
        String sql = switch (spec.getReportFrequency()) {
            case DAILY -> field + " >= CURRENT_DATE - INTERVAL '1 day' AND " + field + " < CURRENT_DATE";
            case WEEKLY -> field + " >= DATE_TRUNC('week', CURRENT_DATE - INTERVAL '7 days') AND " + field
                    + " < DATE_TRUNC('week', CURRENT_DATE)";
            case MONTHLY -> field + " >= DATE_TRUNC('month', CURRENT_DATE - INTERVAL '1 month') AND " + field
                    + " < DATE_TRUNC('month', CURRENT_DATE)";
            default -> "";
        };
        return sql.isEmpty() ? PostgresStatement.EMPTY : new PostgresStatement(sql, List.of());
    }
}
