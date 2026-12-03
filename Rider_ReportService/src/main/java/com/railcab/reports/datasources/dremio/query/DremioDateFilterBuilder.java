package com.railcab.reports.datasources.dremio.query;

import java.time.Instant;
import java.time.LocalDate;
import java.util.StringJoiner;

import org.springframework.stereotype.Component;

import com.railcab.reports.constants.EnumHelper.DateFieldType;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;

@Component
public final class DremioDateFilterBuilder {

	private final DremioDateRangeResolver dateRangeResolver;

	public DremioDateFilterBuilder(DremioDateRangeResolver dateRangeResolver) {
		this.dateRangeResolver = dateRangeResolver;
	}

	/**
	 * Builds Dremio SQL WHERE clause for date filters
	 */
	public String buildDateFilter(String fieldName, DateFieldType fieldType, ReportSpec spec) {
		return switch (fieldType) {
		case STRING -> buildForString(fieldName, spec);
		case DATE -> buildForDate(fieldName, spec);
		case DATETIME -> buildForDateTime(fieldName, spec);
		};
	}

	// ------------------------------------------------------
	// STRING (yyyy-MM-dd)
	// Mongo: gte start AND lt endExclusive
	// ------------------------------------------------------
	private String buildForString(String field, ReportSpec spec) {
		LocalDate[] range = dateRangeResolver.getDateRange(spec);
		String start = range[0].toString();
		String endExclusive = range[1].plusDays(1).toString();
		return new StringJoiner(" AND ").add(field + " >= '" + start + "'").add(field + " < '" + endExclusive + "'")
				.toString();
	}

	// ------------------------------------------------------
	// DATE (Mongo Date)
	// Mongo: gte startOfDay AND lte endOfDay
	// ------------------------------------------------------
	private String buildForDate(String field, ReportSpec spec) {
		LocalDate[] range = dateRangeResolver.getDateRange(spec);
		String start = range[0] + " 00:00:00";
		String end = range[1] + " 23:59:59.999";
		return new StringJoiner(" AND ").add(field + " >= TIMESTAMP '" + start + "'")
				.add(field + " <= TIMESTAMP '" + end + "'").toString();
	}

	// ------------------------------------------------------
	// DATETIME (Mongo Instant)
	// Mongo: gte start AND lt end
	// ------------------------------------------------------
	private String buildForDateTime(String field, ReportSpec spec) {
		Instant[] range = dateRangeResolver.getDateTimeRange(spec);
		return new StringJoiner(" AND ").add(field + " >= TIMESTAMP '" + range[0] + "'")
				.add(field + " < TIMESTAMP '" + range[1] + "'").toString();
	}
}
