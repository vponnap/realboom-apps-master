package com.railcab.reports.datasources.dremio.query;

import java.time.Instant;
import java.time.LocalDate;

import com.railcab.reports.setup.reportsconfig.model.ReportSpec;

public interface DremioDateRangeResolver {

	LocalDate[] getDateRange(ReportSpec spec);

	Instant[] getDateTimeRange(ReportSpec spec);
}
