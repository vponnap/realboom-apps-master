package com.railcab.reports.datasources.dremio.query;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.railcab.reports.constants.EnumHelper.ReportFrequencyEnum;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.reportsconfig.model.SearchFilterRequest;

class DremioQueryBuilderEngineTest {

	private final DremioQueryBuilderEngine engine = new DremioQueryBuilderEngine();

	private static SearchFilterRequest f(String name, String value, String type, String op) {
		SearchFilterRequest r = new SearchFilterRequest();
		r.setFieldName(name);
		r.setFieldValue(value);
		r.setFieldType(type);
		r.setOperator(op);
		return r;
	}

	private String where(SearchFilterRequest... filters) {
		return engine.buildWhereClause(List.of(filters));
	}

	@Test
	void emptyOrInvalidFiltersProduceNoWhere() {
		assertEquals("", engine.buildWhereClause(null));
		assertEquals("", engine.buildWhereClause(List.of()));
		List<SearchFilterRequest> invalid = new ArrayList<>();
		invalid.add(null);
		invalid.add(f(null, "x", "STRING", "EQ"));
		invalid.add(f(" ", "x", "STRING", "EQ"));
		invalid.add(f("a", null, "STRING", "EQ"));
		invalid.add(f("a", " ", "STRING", "EQ"));
		assertEquals("", engine.buildWhereClause(invalid));
	}

	@Test
	void stringOperators() {
		assertEquals("WHERE (\"a\" = 'x''y')", where(f("a", "x'y", "string", "EQ")));
		assertEquals("WHERE (\"a\" = 'v')", where(f("a", "v", null, null)));
		assertEquals("WHERE (\"a\" <> 'v')", where(f("a", "v", "STRING", "NE")));
		assertEquals("WHERE (CAST(\"a\" AS VARCHAR) LIKE '%v%')", where(f("a", "v", "STRING", "LIKE")));
		assertEquals("WHERE (CAST(\"a\" AS VARCHAR) LIKE 'v%')", where(f("a", "v", "STRING", "STARTS_WITH")));
		assertEquals("WHERE (CAST(\"a\" AS VARCHAR) LIKE '%v')", where(f("a", "v", "STRING", "ENDS_WITH")));
		assertEquals("WHERE (\"a\" IN ('x','y'))", where(f("a", "x, y", "STRING", "IN")));
		assertEquals("WHERE (\"a\" NOT IN ('x','y'))", where(f("a", "x,y", "STRING", "NOT_IN")));
		assertEquals("WHERE (\"a\" IS NULL)", where(f("a", null, "STRING", "IS_NULL")));
		assertEquals("WHERE (\"a\" IS NOT NULL)", where(f("a", null, "STRING", "IS_NOT_NULL")));
		assertEquals("WHERE (\"a\" > 'v')", where(f("a", "v", "STRING", "GT")));
		assertEquals("WHERE (\"a\" >= 'v')", where(f("a", "v", "STRING", "GE")));
		assertEquals("WHERE (\"a\" < 'v')", where(f("a", "v", "STRING", "LT")));
		assertEquals("WHERE (\"a\" <= 'v')", where(f("a", "v", "STRING", "LE")));
		// unsupported operator drops the filter rather than failing the whole query
		assertEquals("", where(f("a", "v", "STRING", "BETWEEN")));
	}

	@Test
	void numericOperators() {
		assertEquals("WHERE (\"a\" = 5)", where(f("a", "5", "INTEGER", "EQ")));
		assertEquals("WHERE (\"a\" <> 5)", where(f("a", "5", "INTEGER", "NE")));
		assertEquals("WHERE (\"a\" > 5)", where(f("a", "5", "INTEGER", "GT")));
		assertEquals("WHERE (\"a\" >= 5)", where(f("a", "5", "INTEGER", "GTE")));
		assertEquals("WHERE (\"a\" < 5)", where(f("a", "5", "INTEGER", "LT")));
		assertEquals("WHERE (\"a\" <= 5)", where(f("a", "5", "INTEGER", "LTE")));
		assertEquals("", where(f("a", "5", "INTEGER", "LIKE")));
		assertEquals("", where(f("a", "notnum", "INTEGER", "EQ")));

		assertEquals("WHERE (\"a\" = 5)", where(f("a", "5", "BIGINT", "EQ")));
		assertEquals("WHERE (\"a\" <> 5)", where(f("a", "5", "BIGINT", "NE")));
		assertEquals("WHERE (\"a\" > 5)", where(f("a", "5", "BIGINT", "GT")));
		assertEquals("WHERE (\"a\" >= 5)", where(f("a", "5", "BIGINT", "GTE")));
		assertEquals("WHERE (\"a\" < 5)", where(f("a", "5", "BIGINT", "LT")));
		assertEquals("WHERE (\"a\" <= 5)", where(f("a", "5", "BIGINT", "LTE")));
		assertEquals("", where(f("a", "5", "BIGINT", "LIKE")));

		assertEquals("WHERE (ABS(CAST(\"a\" AS DOUBLE) - 1.5) < 0.0001)", where(f("a", "1.5", "DOUBLE", "EQ")));
		assertEquals("WHERE (CAST(\"a\" AS DOUBLE) <> 1.5)", where(f("a", "1.5", "DOUBLE", "NE")));
		assertEquals("WHERE (CAST(\"a\" AS DOUBLE) > 1.5)", where(f("a", "1.5", "DOUBLE", "GT")));
		assertEquals("WHERE (CAST(\"a\" AS DOUBLE) >= 1.5)", where(f("a", "1.5", "DOUBLE", "GTE")));
		assertEquals("WHERE (CAST(\"a\" AS DOUBLE) < 1.5)", where(f("a", "1.5", "DOUBLE", "LT")));
		assertEquals("WHERE (CAST(\"a\" AS DOUBLE) <= 1.5)", where(f("a", "1.5", "DOUBLE", "LTE")));
		assertEquals("", where(f("a", "1.5", "DOUBLE", "LIKE")));
		assertEquals("", where(f("a", "abc", "DOUBLE", "EQ")));

		assertEquals("WHERE (CAST(\"a\" AS DECIMAL) = 1.50)", where(f("a", "1.50", "DECIMAL", "EQ")));
		assertEquals("WHERE (CAST(\"a\" AS DECIMAL) <> 1.50)", where(f("a", "1.50", "DECIMAL", "NE")));
		assertEquals("WHERE (CAST(\"a\" AS DECIMAL) > 1.50)", where(f("a", "1.50", "DECIMAL", "GT")));
		assertEquals("WHERE (CAST(\"a\" AS DECIMAL) >= 1.50)", where(f("a", "1.50", "DECIMAL", "GTE")));
		assertEquals("WHERE (CAST(\"a\" AS DECIMAL) < 1.50)", where(f("a", "1.50", "DECIMAL", "LT")));
		assertEquals("WHERE (CAST(\"a\" AS DECIMAL) <= 1.50)", where(f("a", "1.50", "DECIMAL", "LTE")));
		assertEquals("", where(f("a", "1.50", "DECIMAL", "LIKE")));
	}

	@Test
	void booleanDateTimeAndTime() {
		assertEquals("WHERE (\"a\" = true)", where(f("a", "true", "BOOLEAN", "EQ")));
		assertEquals("WHERE (\"a\" IS NULL)", where(f("a", null, "BOOLEAN", "IS_NULL")));
		assertEquals("WHERE (\"a\" IS NOT NULL)", where(f("a", null, "BOOLEAN", "IS_NOT_NULL")));
		assertEquals("", where(f("a", "true", "BOOLEAN", "GT")));

		assertEquals("WHERE (\"a\" >= TIMESTAMP '2024-01-02 00:00:00' AND \"a\" < TIMESTAMP '2024-01-03 00:00:00')",
				where(f("a", "2024-01-02", "DATE", "EQ")));
		assertEquals("WHERE (\"a\" > DATE '2024-01-02')", where(f("a", "2024-01-02T10:00:00", "DATE", "GT")));
		assertEquals("WHERE (\"a\" >= DATE '2024-01-02')", where(f("a", "2024-01-02", "DATE", "GTE")));
		assertEquals("WHERE (\"a\" < DATE '2024-01-02')", where(f("a", "2024-01-02", "DATE", "LT")));
		assertEquals("WHERE (\"a\" <= DATE '2024-01-02')", where(f("a", "2024-01-02", "DATE", "LTE")));
		assertEquals("", where(f("a", "2024-01-02", "DATE", "LIKE")));

		assertEquals("WHERE (\"a\" > TIMESTAMP '2024-01-02 03:04:05')", where(f("a", "2024-01-02T03:04:05Z", "DATETIME", "GT")));
		assertEquals("WHERE (\"a\" >= TIMESTAMP '2024-01-02 03:04:05')", where(f("a", "2024-01-02T03:04:05", "DATETIME", "GTE")));
		assertEquals("WHERE (\"a\" < TIMESTAMP '2024-01-02 00:00:00')", where(f("a", "2024-01-02", "DATETIME", "LT")));
		assertEquals("WHERE (\"a\" <= TIMESTAMP '2024-01-02 03:04:05')", where(f("a", "2024-01-02T03:04:05", "DATETIME", "LTE")));
		assertTrue(where(f("a", "2024-01-02T03:04:05", "DATETIME", "EQ")).contains("TIMESTAMP '2024-01-03 03:04:05'"));
		assertEquals("", where(f("a", "2024-01-02T03:04:05", "DATETIME", "LIKE")));

		assertEquals("WHERE (\"a\" = '10:00')", where(f("a", "10:00", "TIME", "EQ")));
		assertEquals("WHERE (\"a\" > '10:00')", where(f("a", "10:00", "TIME", "GT")));
		assertEquals("WHERE (\"a\" < '10:00')", where(f("a", "10:00", "TIME", "LT")));
		assertEquals("", where(f("a", "10:00", "TIME", "LIKE")));
		assertEquals("", where(f("a", "10:00", "UNKNOWN", "EQ")));
	}

	@Test
	void typeInferenceWhenNotDeclared() {
		assertEquals("WHERE (\"a\" >= TIMESTAMP '2024-01-02 00:00:00' AND \"a\" < TIMESTAMP '2024-01-03 00:00:00')",
				where(f("a", "2024-01-02", null, "EQ")));
		assertTrue(where(f("a", "2024-01-02T03:04:05Z", " ", "EQ")).contains("TIMESTAMP"));
		assertEquals("WHERE (\"a\" = false)", where(f("a", "FALSE", null, "EQ")));
		assertEquals("WHERE (\"a\" = -4)", where(f("a", "-4", null, "EQ")));
		assertEquals("WHERE (CAST(\"a\" AS DECIMAL) = 4.5)", where(f("a", "4.5", null, "EQ")));
		assertEquals("WHERE (\"a\" = 'text')", where(f("a", "text", null, "EQ")));
	}

	@Test
	void identifiersAreQuotedAndCombinedWithConditions() {
		assertEquals("WHERE (\"t\".\"c\" = 'v')", where(f("t.c", "v", "STRING", "EQ")));
		assertEquals("WHERE (\"t\".\"c\" = 'v')", where(f("\"t\".\"c\"", "v", "STRING", "EQ")));
		assertEquals("WHERE (UPPER(a) = 'v')", where(f("UPPER(a)", "v", "STRING", "EQ")));
		assertEquals("WHERE (\"a\"\"b\" = 'v')", where(f("a\"b", "v", "STRING", "EQ")));

		SearchFilterRequest a = f("a", "1", "STRING", "EQ");
		SearchFilterRequest b = f("b", "2", "STRING", "EQ");
		b.setCondition("OR");
		SearchFilterRequest c = f("c", "3", "STRING", "EQ");
		c.setCondition("AND");
		assertEquals("WHERE (\"a\" = '1') OR (\"b\" = '2') AND (\"c\" = '3')", where(a, b, c));
	}

	@Test
	void dateRangeUsesExecutionRangeOrFrequency() {
		ReportSpec custom = new ReportSpec();
		custom.setCustomFromDate(LocalDate.of(2024, 1, 1));
		custom.setCustomToDate(LocalDate.of(2024, 1, 10));
		LocalDate[] r = engine.getDateRange(custom);
		assertEquals(LocalDate.of(2024, 1, 1), r[0]);
		assertEquals(LocalDate.of(2024, 1, 10), r[1]);
		Instant[] t = engine.getDateTimeRange(custom);
		assertEquals(LocalDate.of(2024, 1, 1).atStartOfDay(ZoneOffset.UTC).toInstant(), t[0]);
		assertEquals(LocalDate.of(2024, 1, 11).atStartOfDay(ZoneOffset.UTC).toInstant(), t[1]);

		ReportSpec inverted = new ReportSpec();
		inverted.setCustomFromDate(LocalDate.of(2024, 2, 1));
		inverted.setCustomToDate(LocalDate.of(2024, 1, 1));
		assertThrows(IllegalArgumentException.class, () -> engine.getDateRange(inverted));

		LocalDate today = LocalDate.now(ZoneOffset.UTC);
		ReportSpec daily = new ReportSpec();
		daily.setReportFrequency(ReportFrequencyEnum.DAILY);
		assertEquals(today.minusDays(1), engine.getDateRange(daily)[0]);

		ReportSpec weekly = new ReportSpec();
		weekly.setReportFrequency(ReportFrequencyEnum.WEEKLY);
		LocalDate[] w = engine.getDateRange(weekly);
		assertFalse(w[0].isAfter(w[1]));

		ReportSpec monthly = new ReportSpec();
		monthly.setReportFrequency(ReportFrequencyEnum.MONTHLY);
		LocalDate[] m = engine.getDateRange(monthly);
		assertEquals(1, m[0].getDayOfMonth());

		ReportSpec bad = new ReportSpec();
		bad.setReportFrequency(ReportFrequencyEnum.CUSTOM);
		assertThrows(IllegalArgumentException.class, () -> engine.getDateRange(bad));
	}
}
