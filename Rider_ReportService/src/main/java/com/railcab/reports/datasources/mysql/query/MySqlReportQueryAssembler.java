package com.railcab.reports.datasources.mysql.query;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Component;

import com.railcab.reports.constants.EnumHelper;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.datasources.mysql.MySqlConstants;
import com.railcab.reports.setup.reportsconfig.model.JoinConfig;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;

import lombok.RequiredArgsConstructor;

/**
 * Assembles the full {@code SELECT} / {@code COUNT} statements for a report from its {@link ReportSpec}: projection,
 * joins, user filters, the reporting-period window and the merchant restriction.
 */
@Component
@RequiredArgsConstructor
public class MySqlReportQueryAssembler {

    private final MySqlQueryBuilderEngine filterEngine;

    /** {@code SELECT <columns> FROM <table> [joins] [WHERE ...] LIMIT n}. {@code database} may be null. */
    public MySqlStatement buildSelect(String database, String table, ReportSpec spec, String merchantId, int limit) {
        boolean joined = hasJoins(spec);
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder(ReportsConstants.SQL_SELECT).append(projection(spec, table, joined));
        sql.append(ReportsConstants.SQL_FROM).append(fromClause(database, table, joined));
        if (joined) {
            sql.append(buildJoins(database, table, spec, params));
        }
        MySqlStatement where = buildWhere(table, spec, merchantId, joined);
        sql.append(where.isEmpty() ? "" : " " + where.sql());
        params.addAll(where.params());
        sql.append(ReportsConstants.SQL_LIMIT).append(limit);
        return new MySqlStatement(sql.toString(), params);
    }

    /** {@code SELECT COUNT(1) AS cnt FROM <table> [joins] [WHERE ...]}, with the same filters as the select. */
    public MySqlStatement buildCount(String database, String table, ReportSpec spec, String merchantId) {
        boolean joined = hasJoins(spec);
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder(ReportsConstants.SQL_SELECT)
                .append("COUNT(1) AS ").append(MySqlConstants.COUNT_ALIAS)
                .append(ReportsConstants.SQL_FROM).append(fromClause(database, table, joined));
        if (joined) {
            sql.append(buildJoins(database, table, spec, params));
        }
        MySqlStatement where = buildWhere(table, spec, merchantId, joined);
        sql.append(where.isEmpty() ? "" : " " + where.sql());
        params.addAll(where.params());
        return new MySqlStatement(sql.toString(), params);
    }

    // ---------------------------------------------------------------- projection

    private String projection(ReportSpec spec, String table, boolean joined) {
        Map<String, String> columns = resolveColumns(spec, table);
        if (columns.isEmpty()) {
            return joined ? MySqlIdentifiers.quote(table) + ".*" : "*";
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
                return MySqlIdentifiers.quote(owner) + "." + MySqlIdentifiers.quote(parts[1]) + " AS "
                        + MySqlIdentifiers.quote(label);
            }
        }
        String source = joined ? MySqlIdentifiers.quote(table) + "." + MySqlIdentifiers.quote(label)
                : MySqlIdentifiers.quote(label);
        return source + " AS " + MySqlIdentifiers.quote(label);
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

    private String fromClause(String database, String table, boolean joined) {
        String qualified = MySqlIdentifiers.qualifiedTable(database, table);
        return joined ? qualified + " " + MySqlIdentifiers.quote(table) : qualified;
    }

    private String buildJoins(String database, String table, ReportSpec spec, List<Object> params) {
        StringBuilder joins = new StringBuilder();
        for (JoinConfig join : spec.getJoins()) {
            String alias = joinAlias(join);
            joins.append(join.getJoinType() == EnumHelper.JoinType.INNER ? " INNER JOIN " : " LEFT JOIN ")
                    .append(MySqlIdentifiers.qualifiedTable(database, join.getFromCollection())).append(" ")
                    .append(MySqlIdentifiers.quote(alias)).append(" ON ")
                    .append(MySqlIdentifiers.quote(table)).append(".")
                    .append(MySqlIdentifiers.quote(join.getLocalField())).append(" = ")
                    .append(MySqlIdentifiers.quote(alias)).append(".")
                    .append(MySqlIdentifiers.quote(join.getForeignField()));
            if (join.getJoinDateField() != null && !join.getJoinDateField().isBlank()
                    && !hasDateFieldOverride(spec, table)) {
                MySqlStatement window = periodWindow(
                        MySqlIdentifiers.quote(alias) + "." + MySqlIdentifiers.quote(join.getJoinDateField()), spec);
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

    private MySqlStatement buildWhere(String table, ReportSpec spec, String merchantId, boolean joined) {
        if (spec == null) {
            return MySqlStatement.EMPTY;
        }
        List<String> conditions = new ArrayList<>();
        List<Object> params = new ArrayList<>();

        if (!hasDateFieldOverride(spec, table)) {
            String dateField = resolveDateField(spec, table);
            if (dateField != null) {
                MySqlStatement window = periodWindow(qualify(table, dateField, joined), spec);
                if (!window.isEmpty()) {
                    conditions.add("(" + window.sql() + ")");
                    params.addAll(window.params());
                }
            }
        }

        MySqlStatement filters = filterEngine.buildWhereClause(spec.getFilters());
        if (!filters.isEmpty()) {
            conditions.add(filters.sql().substring(ReportsConstants.SQL_WHERE.length()).trim());
            params.addAll(filters.params());
        }

        if (spec.isMerchantSpecific()) {
            if (merchantId == null || merchantId.isBlank()) {
                throw new IllegalArgumentException(MySqlConstants.MSG_MERCHANT_REQUIRED);
            }
            conditions.add(qualify(table, MySqlConstants.MERCHANT_COLUMN, joined) + " = ?");
            params.add(merchantId.trim());
        }

        if (conditions.isEmpty()) {
            return MySqlStatement.EMPTY;
        }
        return new MySqlStatement(ReportsConstants.SQL_WHERE + " " + String.join(" AND ", conditions), params);
    }

    private String qualify(String table, String column, boolean joined) {
        return joined ? MySqlIdentifiers.quote(table) + "." + MySqlIdentifiers.quote(column)
                : MySqlIdentifiers.quote(column);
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
     * A user filter on the report's date column replaces the automatic reporting-period window (same rule as the other
     * sources).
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
        return fieldName.replace("`", "").replace("\"", "").trim();
    }

    /**
     * The reporting period for {@code field}: an explicit execution date range when the run has one (inclusive of the
     * last day), otherwise the previous day / Monday-based week / calendar month for DAILY / WEEKLY / MONTHLY reports.
     */
    private MySqlStatement periodWindow(String field, ReportSpec spec) {
        if (spec.hasExecutionDateRange()) {
            LocalDate from = spec.getExecutionFromDate();
            LocalDate to = spec.getExecutionToDate();
            if (from.isAfter(to)) {
                throw new IllegalArgumentException("execution fromDate must be on or before execution toDate");
            }
            return new MySqlStatement(field + " >= ? AND " + field + " < ?",
                    List.of(from.atStartOfDay(), to.plusDays(1).atStartOfDay()));
        }
        if (spec.getReportFrequency() == null) {
            return MySqlStatement.EMPTY;
        }
        String thisMonday = "DATE_SUB(CURDATE(), INTERVAL WEEKDAY(CURDATE()) DAY)";
        String lastMonday = "DATE_SUB(CURDATE(), INTERVAL WEEKDAY(CURDATE()) + 7 DAY)";
        String thisMonth = "DATE_FORMAT(CURDATE(), '%Y-%m-01')";
        String lastMonth = "DATE_SUB(DATE_FORMAT(CURDATE(), '%Y-%m-01'), INTERVAL 1 MONTH)";
        String sql = switch (spec.getReportFrequency()) {
            case DAILY -> field + " >= DATE_SUB(CURDATE(), INTERVAL 1 DAY) AND " + field + " < CURDATE()";
            case WEEKLY -> field + " >= " + lastMonday + " AND " + field + " < " + thisMonday;
            case MONTHLY -> field + " >= " + lastMonth + " AND " + field + " < " + thisMonth;
            default -> "";
        };
        return sql.isEmpty() ? MySqlStatement.EMPTY : new MySqlStatement(sql, List.of());
    }
}
