package com.railcab.reports.datasources.dremio.query;

import java.time.Instant;
import java.time.LocalDate;

import org.springframework.stereotype.Component;

import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.datasources.mongo.query.MongoQueryBuilderEngine;

@Component
public class DefaultDremioDateRangeResolver implements DremioDateRangeResolver {

	private final MongoQueryBuilderEngine mongoQueryBuilderEngine;

	public DefaultDremioDateRangeResolver(MongoQueryBuilderEngine mongoQueryBuilderEngine) {
		this.mongoQueryBuilderEngine = mongoQueryBuilderEngine;
	}

	@Override
	public LocalDate[] getDateRange(ReportSpec spec) {
		return mongoQueryBuilderEngine.getDateRange(spec);
	}

	@Override
	public Instant[] getDateTimeRange(ReportSpec spec) {
		return mongoQueryBuilderEngine.getDateTimeRange(spec);
	}
}
