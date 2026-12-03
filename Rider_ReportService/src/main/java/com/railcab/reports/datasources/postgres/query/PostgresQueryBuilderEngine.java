package com.railcab.reports.datasources.postgres.query;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;

import org.springframework.stereotype.Component;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.setup.reportsconfig.model.SearchFilterRequest;

import lombok.extern.slf4j.Slf4j;

/**
 * Turns report filters into a parameterised PostgreSQL {@code WHERE} clause. Mirrors the filter semantics of the Dremio
 * builder (same types and operators), but binds every value instead of escaping it into the SQL text.
 */
@Slf4j
@Component
public class PostgresQueryBuilderEngine {

    /**
     * Builds {@code WHERE (a) AND (b)...} (without the keyword when {@code withKeyword} is false). Filters that are
     * incomplete or cannot be built are skipped with a log line, as in the other engines.
     */
    public PostgresStatement buildWhereClause(List<SearchFilterRequest> filters) {
        if (filters == null || filters.isEmpty()) {
            return PostgresStatement.EMPTY;
        }
        StringBuilder where = new StringBuilder();
        List<Object> params = new ArrayList<>();
        boolean first = true;
        for (int i = 0; i < filters.size(); i++) {
            SearchFilterRequest filter = filters.get(i);
            if (!isValid(filter)) {
                log.warn("Skipping invalid PostgreSQL filter at index {}", i);
                continue;
            }
            PostgresStatement condition;
            try {
                condition = buildSingleFilter(filter);
            } catch (RuntimeException ex) {
                log.error("Failed to build PostgreSQL filter for field {}", filter.getFieldName(), ex);
                continue;
            }
            if (!first) {
                where.append("OR".equalsIgnoreCase(filter.getCondition()) ? " OR " : " AND ");
            }
            where.append("(").append(condition.sql()).append(")");
            params.addAll(condition.params());
            first = false;
        }
        if (where.length() == 0) {
            return PostgresStatement.EMPTY;
        }
        return new PostgresStatement(ReportsConstants.SQL_WHERE + " " + where, params);
    }

    private PostgresStatement buildSingleFilter(SearchFilterRequest filter) {
        String field = PostgresIdentifiers.quoteReference(filter.getFieldName());
        String type = normalizeType(filter);
        String operator = normalizeOperator(filter.getOperator());
        String value = filter.getFieldValue();
        return switch (type) {
            case "STRING" -> buildString(field, operator, value);
            case "INTEGER", "BIGINT" -> buildNumber(field, operator, Long.parseLong(value.trim()));
            case "DECIMAL" -> buildNumber(field, operator, new BigDecimal(value.trim()));
            case "DOUBLE" -> buildDouble(field, operator, value);
            case "BOOLEAN" -> buildBoolean(field, operator, value);
            case "DATE" -> buildDate(field, operator, value);
            case "DATETIME" -> buildDateTime(field, operator, value);
            case "TIME" -> buildTime(field, operator, value);
            default -> throw new IllegalArgumentException(ReportsConstants.ERR_UNSUPPORTED_FIELD_TYPE_PREFIX + type);
        };
    }

    private PostgresStatement buildString(String field, String op, String value) {
        boolean pattern = op.equals("LIKE") || op.equals("STARTS_WITH") || op.equals("ENDS_WITH");
        String col = pattern ? "CAST(" + field + " AS TEXT)" : field;
        return switch (op) {
            case "EQ" -> single(col + " = ?", value);
            case "NE" -> single(col + " <> ?", value);
            case "LIKE" -> single(col + " LIKE ? ESCAPE '\\'", "%" + escapeLike(value) + "%");
            case "STARTS_WITH" -> single(col + " LIKE ? ESCAPE '\\'", escapeLike(value) + "%");
            case "ENDS_WITH" -> single(col + " LIKE ? ESCAPE '\\'", "%" + escapeLike(value));
            case "IN" -> inList(col, "IN", value);
            case "NOT_IN" -> inList(col, "NOT IN", value);
            case "IS_NULL" -> new PostgresStatement(field + " IS NULL", List.of());
            case "IS_NOT_NULL" -> new PostgresStatement(field + " IS NOT NULL", List.of());
            case "GT" -> single(col + " > ?", value);
            case "GTE" -> single(col + " >= ?", value);
            case "LT" -> single(col + " < ?", value);
            case "LTE" -> single(col + " <= ?", value);
            default -> throw new IllegalArgumentException(ReportsConstants.ERR_UNSUPPORTED_STRING_OP_PREFIX + op);
        };
    }

    private PostgresStatement buildNumber(String field, String op, Object value) {
        return switch (op) {
            case "EQ" -> single(field + " = ?", value);
            case "NE" -> single(field + " <> ?", value);
            case "GT" -> single(field + " > ?", value);
            case "GTE" -> single(field + " >= ?", value);
            case "LT" -> single(field + " < ?", value);
            case "LTE" -> single(field + " <= ?", value);
            default -> throw new IllegalArgumentException(ReportsConstants.ERR_UNSUPPORTED_INTEGER_OP_PREFIX + op);
        };
    }

    private PostgresStatement buildDouble(String field, String op, String value) {
        double v;
        try {
            v = Double.parseDouble(value.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid DOUBLE value: " + value);
        }
        String col = "CAST(" + field + " AS DOUBLE PRECISION)";
        return switch (op) {
            case "EQ" -> single("ABS(" + col + " - ?) < 0.0001", v);
            case "NE" -> single(col + " <> ?", v);
            case "GT" -> single(col + " > ?", v);
            case "GTE" -> single(col + " >= ?", v);
            case "LT" -> single(col + " < ?", v);
            case "LTE" -> single(col + " <= ?", v);
            default -> throw new IllegalArgumentException(ReportsConstants.ERR_UNSUPPORTED_DECIMAL_OP_PREFIX + op);
        };
    }

    private PostgresStatement buildBoolean(String field, String op, String value) {
        return switch (op) {
            case "EQ" -> single(field + " = ?", Boolean.parseBoolean(value.trim()));
            case "IS_NULL" -> new PostgresStatement(field + " IS NULL", List.of());
            case "IS_NOT_NULL" -> new PostgresStatement(field + " IS NOT NULL", List.of());
            default -> throw new IllegalArgumentException(ReportsConstants.ERR_UNSUPPORTED_BOOLEAN_OP_PREFIX + op);
        };
    }

    private PostgresStatement buildDate(String field, String op, String value) {
        // A date+time picker may send a full ISO value; keep just the date part.
        LocalDate d = LocalDate.parse(value.trim().length() > 10 ? value.trim().substring(0, 10) : value.trim());
        return switch (op) {
            case "EQ" -> range(field, d.atStartOfDay(), d.plusDays(1).atStartOfDay());
            case "GT" -> single(field + " > ?", d);
            case "GTE" -> single(field + " >= ?", d);
            case "LT" -> single(field + " < ?", d);
            case "LTE" -> single(field + " <= ?", d);
            default -> throw new IllegalArgumentException(ReportsConstants.ERR_UNSUPPORTED_DATE_OP_PREFIX + op);
        };
    }

    private PostgresStatement buildDateTime(String field, String op, String value) {
        LocalDateTime dt = parseDateTime(value.trim());
        return switch (op) {
            case "EQ" -> range(field, dt, dt.plusDays(1));
            case "GT" -> single(field + " > ?", dt);
            case "GTE" -> single(field + " >= ?", dt);
            case "LT" -> single(field + " < ?", dt);
            case "LTE" -> single(field + " <= ?", dt);
            default -> throw new IllegalArgumentException(ReportsConstants.ERR_UNSUPPORTED_DATETIME_OP_PREFIX + op);
        };
    }

    private PostgresStatement buildTime(String field, String op, String value) {
        LocalTime t = LocalTime.parse(value.trim());
        return switch (op) {
            case "EQ" -> single(field + " = ?", t);
            case "GT" -> single(field + " > ?", t);
            case "GTE" -> single(field + " >= ?", t);
            case "LT" -> single(field + " < ?", t);
            case "LTE" -> single(field + " <= ?", t);
            default -> throw new IllegalArgumentException(ReportsConstants.ERR_UNSUPPORTED_TIME_OP_PREFIX + op);
        };
    }

    /** A bare date, an ISO instant (trailing Z) or a local date-time; filters are compared in UTC. */
    private LocalDateTime parseDateTime(String value) {
        if (value.length() == 10) {
            return LocalDate.parse(value).atStartOfDay();
        }
        try {
            return LocalDateTime.ofInstant(Instant.parse(value), ZoneOffset.UTC);
        } catch (DateTimeParseException ex) {
            return LocalDateTime.parse(value);
        }
    }

    private PostgresStatement range(String field, LocalDateTime start, LocalDateTime end) {
        String sql = new StringJoiner(" AND ").add(field + " >= ?").add(field + " < ?").toString();
        return new PostgresStatement(sql, List.of(start, end));
    }

    private PostgresStatement inList(String col, String keyword, String csv) {
        List<Object> values = new ArrayList<>();
        StringJoiner marks = new StringJoiner(",");
        for (String part : csv.split(",")) {
            values.add(part.trim());
            marks.add("?");
        }
        return new PostgresStatement(col + " " + keyword + " (" + marks + ")", values);
    }

    private PostgresStatement single(String sql, Object param) {
        return new PostgresStatement(sql, List.of(param));
    }

    private String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private boolean isValid(SearchFilterRequest f) {
        if (f == null || f.getFieldName() == null || f.getFieldName().isBlank()) {
            return false;
        }
        String operator = normalizeOperator(f.getOperator());
        if ("IS_NULL".equals(operator) || "IS_NOT_NULL".equals(operator)) {
            return true;
        }
        return f.getFieldValue() != null && !f.getFieldValue().isBlank();
    }

    private String normalizeOperator(String op) {
        if (op == null || op.isBlank()) {
            return "EQ";
        }
        return switch (op.trim().toUpperCase()) {
            case "GE" -> "GTE";
            case "LE" -> "LTE";
            default -> op.trim().toUpperCase();
        };
    }

    private String normalizeType(SearchFilterRequest filter) {
        String type = filter.getFieldType();
        if (type != null && !type.isBlank()) {
            return type.trim().toUpperCase();
        }
        String value = filter.getFieldValue();
        if (value == null || value.isBlank()) {
            return "STRING";
        }
        if (value.matches("\\d{4}-\\d{2}-\\d{2}")) {
            return "DATE";
        }
        if (value.matches("\\d{4}-\\d{2}-\\d{2}T.*")) {
            return "DATETIME";
        }
        if ("true".equalsIgnoreCase(value) || "false".equalsIgnoreCase(value)) {
            return "BOOLEAN";
        }
        if (value.matches("-?\\d+")) {
            return "INTEGER";
        }
        if (value.matches("-?\\d+\\.\\d+")) {
            return "DECIMAL";
        }
        return "STRING";
    }
}
