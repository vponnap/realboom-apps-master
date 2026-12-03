package com.railcab.reports.validation.spec.request;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.railcab.reports.setup.reportsconfig.model.ReportScheduleConfig;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;

class ReportSpecDateRangeSpecificationTest {

	private final ReportSpecDateRangeSpecification specification = new ReportSpecDateRangeSpecification();

	@Test
	void shouldAcceptCompleteDateRanges() {
		ReportSpec spec = new ReportSpec();
		spec.setManualFromDate(LocalDate.parse("2026-05-01"));
		spec.setManualToDate(LocalDate.parse("2026-05-10"));
		spec.setCustomFromDate(LocalDate.parse("2026-06-01"));
		spec.setCustomToDate(LocalDate.parse("2026-06-10"));

		ReportScheduleConfig schedule = new ReportScheduleConfig();
		schedule.setScheduledFromDate(LocalDate.parse("2026-07-01"));
		schedule.setScheduledToDate(LocalDate.parse("2026-07-10"));
		spec.setSchedules(List.of(schedule));

		assertFalse(specification.validate(spec).isPresent());
	}

	@Test
	void shouldRejectPartialManualDateRange() {
		ReportSpec spec = new ReportSpec();
		spec.setManualFromDate(LocalDate.parse("2026-05-01"));

		assertTrue(specification.validate(spec).isPresent());
	}

	@Test
	void shouldRejectInvertedCustomDateRange() {
		ReportSpec spec = new ReportSpec();
		spec.setCustomFromDate(LocalDate.parse("2026-05-10"));
		spec.setCustomToDate(LocalDate.parse("2026-05-01"));

		assertTrue(specification.validate(spec).isPresent());
	}

	@Test
	void shouldRejectPartialScheduleDateRange() {
		ReportSpec spec = new ReportSpec();
		ReportScheduleConfig schedule = new ReportScheduleConfig();
		schedule.setScheduledToDate(LocalDate.parse("2026-05-01"));
		spec.setSchedules(List.of(schedule));

		assertTrue(specification.validate(spec).isPresent());
	}
}
