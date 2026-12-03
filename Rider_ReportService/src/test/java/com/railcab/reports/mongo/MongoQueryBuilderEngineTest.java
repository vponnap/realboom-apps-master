package com.railcab.reports.mongo;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import com.railcab.reports.constants.EnumHelper.ReportFrequencyEnum;
import com.railcab.reports.setup.reportsconfig.model.ReportScheduleConfig;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.datasources.mongo.query.MongoQueryBuilderEngine;

class MongoQueryBuilderEngineTest {

	private final MongoQueryBuilderEngine engine = new MongoQueryBuilderEngine();

	@Test
	void shouldPreferCustomDateRangeOverFrequencyRange() {
		ReportSpec spec = new ReportSpec();
		spec.setReportFrequency(ReportFrequencyEnum.DAILY);
		spec.setCustomFromDate(LocalDate.parse("2026-05-01"));
		spec.setCustomToDate(LocalDate.parse("2026-05-10"));

		assertArrayEquals(new LocalDate[] {
				LocalDate.parse("2026-05-01"),
				LocalDate.parse("2026-05-10")
		}, engine.getDateRange(spec));
		assertArrayEquals(new Instant[] {
				Instant.parse("2026-05-01T00:00:00Z"),
				Instant.parse("2026-05-11T00:00:00Z")
		}, engine.getDateTimeRange(spec));
	}

	@Test
	void shouldUseManualDateRangeWhenPresent() {
		ReportSpec spec = new ReportSpec();
		spec.setReportFrequency(ReportFrequencyEnum.MONTHLY);
		spec.setManualFromDate(LocalDate.parse("2026-04-01"));
		spec.setManualToDate(LocalDate.parse("2026-04-15"));

		assertArrayEquals(new LocalDate[] {
				LocalDate.parse("2026-04-01"),
				LocalDate.parse("2026-04-15")
		}, engine.getDateRange(spec));
	}

	@Test
	void shouldUseScheduledDateRangeWhenPresent() {
		ReportSpec spec = new ReportSpec();
		spec.setReportFrequency(ReportFrequencyEnum.WEEKLY);
		ReportScheduleConfig schedule = new ReportScheduleConfig();
		schedule.setScheduledFromDate(LocalDate.parse("2026-03-01"));
		schedule.setScheduledToDate(LocalDate.parse("2026-03-07"));
		spec.setSchedules(java.util.List.of(schedule));

		assertArrayEquals(new LocalDate[] {
				LocalDate.parse("2026-03-01"),
				LocalDate.parse("2026-03-07")
		}, engine.getDateRange(spec));
	}

	@Test
	void shouldRejectInvertedCustomDateRange() {
		ReportSpec spec = new ReportSpec();
		spec.setCustomFromDate(LocalDate.parse("2026-05-10"));
		spec.setCustomToDate(LocalDate.parse("2026-05-01"));

		assertThrows(IllegalArgumentException.class, () -> engine.getDateRange(spec));
	}
}
