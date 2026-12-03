package com.railcab.reports.datasources.dremio.query;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;

import org.springframework.stereotype.Component;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.reportsconfig.model.SearchFilterRequest;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
public class DremioQueryBuilderEngine {

	/*
	 * =========ENTRY POINT ========
	 */
	public String buildWhereClause(List<SearchFilterRequest> filters) {
		if (filters == null || filters.isEmpty()) {
			return "";
		}
		StringBuilder where = new StringBuilder();
		boolean first = true;
		for (int i = 0; i < filters.size(); i++) {
			SearchFilterRequest filter = filters.get(i);
			if (!isValid(filter)) {
				log.warn(ReportsConstants.LOG_DREMIO_SKIP_INVALID_FILTER, i);
				continue;
			}
			String condition = filter.getCondition();
			String sql;
			try {
				sql = buildSingleFilter(filter);
			} catch (Exception ex) {
				log.error(ReportsConstants.LOG_DREMIO_BUILD_SQL_FAILED, filter, ex);
				continue;
			}
			if (!first) {
				where.append(" ").append("OR".equalsIgnoreCase(condition) ? "OR" : "AND").append(" ");
			}
			where.append("(").append(sql).append(")");
			first = false;
		}
		return where.length() == 0 ? "" : "WHERE " + where;
	}

	/*
	 * =========== FILTER DISPATCH ==========
	 */
	private String buildSingleFilter(SearchFilterRequest filter) {
		String field = quoteIdentifier(filter.getFieldName());
		String type = normalizeType(filter);
		String operator = normalizeOperator(filter.getOperator());
		String value = filter.getFieldValue();

		return switch (type) {
		case "STRING" -> buildString(field, operator, value);
		case "INTEGER" -> buildInteger(field, operator, value);
		case "DOUBLE" -> buildDouble(field, operator, value);
		case "BIGINT" -> buildBigInt(field, operator, value);
		case "DECIMAL" -> buildDecimal(field, operator, value);
		case "BOOLEAN" -> buildBoolean(field, operator, value);
		case "DATE" -> buildDate(field, operator, value);
		case "DATETIME" -> buildDateTime(field, operator, value);
		case "TIME" -> buildTime(field, operator, value);

		default -> throw new IllegalArgumentException(ReportsConstants.ERR_UNSUPPORTED_FIELD_TYPE_PREFIX + type);
		};
	}

	/*
	 * ========= STRING ===========
	 */
	private String buildString(String field, String op, String value) {
		boolean isPattern = switch (op) {
		case "LIKE", "STARTS_WITH", "ENDS_WITH" -> true;
		default -> false;
		};
		String col = isPattern ? "CAST(" + field + " AS VARCHAR)" : field;
		String escapedValue = escapeSqlLiteral(value);
		return switch (op) {
		case "EQ" -> col + " = '" + escapedValue + "'";
		case "NE" -> col + " <> '" + escapedValue + "'";
		case "LIKE" -> col + " LIKE '%" + escapedValue + "%'";
		case "STARTS_WITH" -> col + " LIKE '" + escapedValue + "%'";
		case "ENDS_WITH" -> col + " LIKE '%" + escapedValue + "'";
		case "IN" -> col + " IN (" + quotedCsv(value) + ")";
		case "NOT_IN" -> col + " NOT IN (" + quotedCsv(value) + ")";
		case "IS_NULL" -> field + " IS NULL";
		case "IS_NOT_NULL" -> field + " IS NOT NULL";
		// Lexicographic comparison -- matches the Mongo STRING GT/GTE/LT/LTE behavior, and
		// works correctly for zero-padded date-like strings (yyyy-MM-dd) as well as plain text.
		case "GT" -> col + " > '" + escapedValue + "'";
		case "GTE" -> col + " >= '" + escapedValue + "'";
		case "LT" -> col + " < '" + escapedValue + "'";
		case "LTE" -> col + " <= '" + escapedValue + "'";
		default -> throw new IllegalArgumentException(ReportsConstants.ERR_UNSUPPORTED_STRING_OP_PREFIX + op);
		};
	}

	/*
	 * =========== INTEGER ========
	 */

	private String buildInteger(String field, String op, String value) {
		long v = Long.parseLong(value);
		return switch (op) {
		case "EQ" -> field + " = " + v;
		case "NE" -> field + " <> " + v;
		case "GT" -> field + " > " + v;
		case "GTE" -> field + " >= " + v;
		case "LT" -> field + " < " + v;
		case "LTE" -> field + " <= " + v;
//		case "BETWEEN" -> field + " BETWEEN " + v + " AND " + Long.parseLong(end);
		default -> throw new IllegalArgumentException(ReportsConstants.ERR_UNSUPPORTED_INTEGER_OP_PREFIX + op);
		};
	}

	/*
	 * ========== DECIMAL (SAFE STRING → DECIMAL) ===============
	 */

	private String buildDecimal(String field, String op, String value) {
		BigDecimal v = new BigDecimal(value);
//		BigDecimal ev = end != null ? new BigDecimal(end) : null;
		return switch (op) {
		case "EQ" -> "CAST(" + field + " AS DECIMAL) = " + v;
		case "NE" -> "CAST(" + field + " AS DECIMAL) <> " + v;
		case "GT" -> "CAST(" + field + " AS DECIMAL) > " + v;
		case "GTE" -> "CAST(" + field + " AS DECIMAL) >= " + v;
		case "LT" -> "CAST(" + field + " AS DECIMAL) < " + v;
		case "LTE" -> "CAST(" + field + " AS DECIMAL) <= " + v;
//		case "BETWEEN" -> "CAST(" + field + " AS DECIMAL) BETWEEN " + v + " AND " + ev;
		default -> throw new IllegalArgumentException(ReportsConstants.ERR_UNSUPPORTED_DECIMAL_OP_PREFIX + op);
		};
	}

	/*
	 * ======= BOOLEAN =============
	 */
	private String buildBoolean(String field, String op, String value) {
		return switch (op) {
		case "EQ" -> field + " = " + Boolean.parseBoolean(value);
		case "IS_NULL" -> field + " IS NULL";
		case "IS_NOT_NULL" -> field + " IS NOT NULL";
		default -> throw new IllegalArgumentException(ReportsConstants.ERR_UNSUPPORTED_BOOLEAN_OP_PREFIX + op);
		};
	}

	/*
	 * ============== DATE (yyyy-MM-dd) =================
	 */
	private String buildDate(String field, String op, String value) {
		// Tolerate a full ISO datetime value (e.g. from a date+time picker) by taking just the
		// date portion, instead of letting LocalDate.parse throw and have the filter silently
		// dropped by buildWhereClause's catch-and-continue.
		LocalDate d = LocalDate.parse(value.length() > 10 ? value.substring(0, 10) : value);
		return switch (op) {
		case "EQ" -> range(field, d.atStartOfDay(), d.plusDays(1).atStartOfDay());
		case "GT" -> field + " > DATE '" + d + "'";
		case "GTE" -> field + " >= DATE '" + d + "'";
		case "LT" -> field + " < DATE '" + d + "'";
		case "LTE" -> field + " <= DATE '" + d + "'";
//		case "BETWEEN" -> range(field, d.atStartOfDay(), LocalDate.parse(end).plusDays(1).atStartOfDay());
		default -> throw new IllegalArgumentException(ReportsConstants.ERR_UNSUPPORTED_DATE_OP_PREFIX + op);
		};
	}

	/*
	 * ============ DATETIME (ISO / Instant) ==========
	 */
	// Dremio requires TIMESTAMP literals as 'yyyy-MM-dd HH:mm:ss' -- LocalDateTime.toString()
	// produces ISO format ('T' separator, seconds omitted when zero), which Dremio rejects as
	// an "Illegal TIMESTAMP literal".
	private static final DateTimeFormatter DREMIO_TIMESTAMP_FORMAT = DateTimeFormatter.ofPattern(ReportsConstants.DATE_TIME_FORMAT_YYYY_MM_DD_HH_MM_SS);

	private String buildDateTime(String field, String op, String value) {
		LocalDateTime dt = parseDateTimeValue(value);
		return switch (op) {
		case "EQ" -> range(field, dt, dt.plusDays(1));
		case "GT" -> field + " > TIMESTAMP '" + dt.format(DREMIO_TIMESTAMP_FORMAT) + "'";
		case "GTE" -> field + " >= TIMESTAMP '" + dt.format(DREMIO_TIMESTAMP_FORMAT) + "'";
		case "LT" -> field + " < TIMESTAMP '" + dt.format(DREMIO_TIMESTAMP_FORMAT) + "'";
		case "LTE" -> field + " <= TIMESTAMP '" + dt.format(DREMIO_TIMESTAMP_FORMAT) + "'";
//		case "BETWEEN" -> range(field, dt, LocalDateTime.parse(end));
		default -> throw new IllegalArgumentException(ReportsConstants.ERR_UNSUPPORTED_DATETIME_OP_PREFIX + op);
		};
	}

	// Accepts a bare date (yyyy-MM-dd), an ISO instant with a zone/offset (e.g. trailing "Z" --
	// what a date+time picker typically sends), or a bare local date-time. LocalDateTime.parse
	// alone rejects the "Z" form, and buildWhereClause silently drops any filter that throws
	// here, so being strict silently ignores the filter instead of failing loudly.
	private LocalDateTime parseDateTimeValue(String value) {
		if (value.length() == 10) {
			return LocalDate.parse(value).atStartOfDay();
		}
		try {
			return LocalDateTime.ofInstant(Instant.parse(value), ZoneOffset.UTC);
		} catch (java.time.format.DateTimeParseException ex) {
			return LocalDateTime.parse(value);
		}
	}

	/*
	 * ========= TIME (HH:mm) ==========
	 */
	private String buildTime(String field, String op, String value) {
		return switch (op) {
		case "EQ" -> field + " = '" + value + "'";
		case "GT" -> field + " > '" + value + "'";
		case "LT" -> field + " < '" + value + "'";
		default -> throw new IllegalArgumentException(ReportsConstants.ERR_UNSUPPORTED_TIME_OP_PREFIX + op);
		};
	}


	private String buildBigInt(String field, String op, String value) {
		long v = Long.parseLong(value);  // BIGINT → still fits in Java long

		return switch (op) {
			case "EQ" -> field + " = " + v;
			case "NE" -> field + " <> " + v;
			case "GT" -> field + " > " + v;
			case "GTE" -> field + " >= " + v;
			case "LT" -> field + " < " + v;
			case "LTE" -> field + " <= " + v;
			default -> throw new IllegalArgumentException(
					ReportsConstants.ERR_UNSUPPORTED_INTEGER_OP_PREFIX + op
			);
		};
	}

	private String buildDouble(String field, String op, String value) {
		double v;
		try {
			v = Double.parseDouble(value);
		} catch (NumberFormatException e) {
			throw new IllegalArgumentException("Invalid DOUBLE value: " + value);
		}

		return switch (op) {
			case "EQ" -> "ABS(CAST(" + field + " AS DOUBLE) - " + v + ") < 0.0001";
			case "NE" -> "CAST(" + field + " AS DOUBLE) <> " + v;
			case "GT" -> "CAST(" + field + " AS DOUBLE) > " + v;
			case "GTE" -> "CAST(" + field + " AS DOUBLE) >= " + v;
			case "LT" -> "CAST(" + field + " AS DOUBLE) < " + v;
			case "LTE" -> "CAST(" + field + " AS DOUBLE) <= " + v;
			default -> throw new IllegalArgumentException(
					ReportsConstants.ERR_UNSUPPORTED_DECIMAL_OP_PREFIX + op
			);
		};
	}
	/*
	 * =========== HELPERS ==================
	 */
	private String range(String field, LocalDateTime start, LocalDateTime end) {
		return new StringJoiner(" AND ").add(field + " >= TIMESTAMP '" + start.format(DREMIO_TIMESTAMP_FORMAT) + "'")
				.add(field + " < TIMESTAMP '" + end.format(DREMIO_TIMESTAMP_FORMAT) + "'").toString();
	}

	private String quotedCsv(String csv) {
		String[] parts = csv.split(",");
		List<String> quoted = new ArrayList<>();
		for (String p : parts) {
			quoted.add("'" + escapeSqlLiteral(p.trim()) + "'");
		}
		return String.join(",", quoted);
	}

//	private boolean isValid(SearchFilterRequest f) {
//		return f != null && f.getFieldName() != null && f.getFieldValue() != null && !f.getFieldName().isBlank()
//				&& !f.getFieldValue().isBlank();
//	}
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

	private String quoteIdentifier(String field) {
		String trimmed = field.trim();
		if (trimmed.startsWith("\"") || trimmed.contains("(")) {
			return trimmed;
		}
		if (trimmed.contains(".")) {
			String[] parts = trimmed.split("\\.");
			List<String> quotedParts = new ArrayList<>();
			for (String part : parts) {
				String identifierPart = part.trim();
				if (identifierPart.startsWith("\"") && identifierPart.endsWith("\"")) {
					quotedParts.add(identifierPart);
				} else {
					quotedParts.add("\"" + identifierPart.replace("\"", "\"\"") + "\"");
				}
			}
			return String.join(".", quotedParts);
		}
		return "\"" + trimmed.replace("\"", "\"\"") + "\"";
	}

	private String escapeSqlLiteral(String value) {
		return value == null ? "" : value.replace("'", "''");
	}

	/*
	 * ============= DATE RANGE (for ReportSpec – parity with Dremio) =============
	 */
	public Instant[] getDateTimeRange(ReportSpec spec) {
		LocalDate[] dates = getDateRange(spec);
		Instant start = dates[0].atStartOfDay(ZoneOffset.UTC).toInstant();
		Instant end = dates[1].plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
		return new Instant[] { start, end };
	}

	public LocalDate[] getDateRange(ReportSpec spec) {
		LocalDate[] executionRange = resolveExecutionDateRange(spec);
		if (executionRange != null) {
			return executionRange;
		}
		LocalDate today = LocalDate.now(ZoneOffset.UTC);
		return switch (spec.getReportFrequency()) {
		case DAILY -> new LocalDate[] { today.minusDays(1), today.minusDays(1) };
		case WEEKLY -> getCustomWeek(today.minusDays(7));
		case MONTHLY -> getMonthlyRange();
		default -> throw new IllegalArgumentException(ReportsConstants.ERR_UNSUPPORTED_FREQUENCY);
		};
	}

	private LocalDate[] resolveExecutionDateRange(ReportSpec spec) {
		if (spec == null || !spec.hasExecutionDateRange()) {
			return null;
		}
		LocalDate from = spec.getExecutionFromDate();
		LocalDate to = spec.getExecutionToDate();
		if (from.isAfter(to)) {
			throw new IllegalArgumentException("execution fromDate must be on or before execution toDate");
		}
		return new LocalDate[] { from, to };
	}

	private LocalDate[] getMonthlyRange() {
		LocalDate today = LocalDate.now();
		LocalDate start = today.minusMonths(2).withDayOfMonth(1);
		LocalDate end = today.minusMonths(1).withDayOfMonth(today.minusMonths(1).lengthOfMonth());
		return new LocalDate[] { start, end };
	}

	private LocalDate[] getCustomWeek(LocalDate date) {
		int day = date.getDayOfMonth();
		int year = date.getYear();
		int month = date.getMonthValue();
		if (day <= 7)
			return new LocalDate[] { LocalDate.of(year, month, 1), LocalDate.of(year, month, 7) };
		if (day <= 14)
			return new LocalDate[] { LocalDate.of(year, month, 8), LocalDate.of(year, month, 14) };
		if (day <= 21)
			return new LocalDate[] { LocalDate.of(year, month, 15), LocalDate.of(year, month, 21) };
		if (day <= 28)
			return new LocalDate[] { LocalDate.of(year, month, 22), LocalDate.of(year, month, 28) };
		return new LocalDate[] { LocalDate.of(year, month, 29), date.withDayOfMonth(date.lengthOfMonth()) };
	}
}
