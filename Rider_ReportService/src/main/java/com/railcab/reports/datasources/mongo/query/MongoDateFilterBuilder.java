package com.railcab.reports.datasources.mongo.query;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.List;

import lombok.extern.slf4j.Slf4j;
import lombok.extern.slf4j.XSlf4j;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.springframework.stereotype.Component;

import com.mongodb.client.model.Filters;
import com.railcab.reports.constants.EnumHelper.DateFieldType;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;

@Component
@Slf4j
public final class MongoDateFilterBuilder {

	private static final ZoneId UTC = ZoneOffset.UTC;

	private final MongoQueryBuilderEngine queryBuilderEngine;

	public MongoDateFilterBuilder(MongoQueryBuilderEngine queryBuilderEngine) {
		this.queryBuilderEngine = queryBuilderEngine;
	}

	public List<Bson> build(String fieldName, DateFieldType fieldType, ReportSpec spec,
							MongoQueryBuilderEngine engine) {
		return switch (fieldType) {
			case STRING -> buildForString(fieldName, spec, engine);
			case DATE -> buildForDate(fieldName, spec, engine);
			case DATETIME -> buildForDateTime(fieldName, spec, engine);
		};
	}

	// STRING (yyyy-MM-dd)
	private static List<Bson> buildForString(String field, ReportSpec spec, MongoQueryBuilderEngine engine) {
		LocalDate[] range = engine.getDateRange(spec);
		String start = range[0].toString();
		String endExclusive = range[1].plusDays(1).toString();
		return List.of(Filters.gte(field, start), Filters.lt(field, endExclusive));
	}

	// DATE (Mongo Date)
	private static List<Bson> buildForDate(String field, ReportSpec spec, MongoQueryBuilderEngine engine) {
		LocalDate[] range = engine.getDateRange(spec);
		Date start = Date.from(range[0].atStartOfDay(UTC).toInstant());
		Date end = Date.from(range[1].atTime(LocalTime.MAX).atZone(UTC).toInstant());
		return List.of(Filters.gte(field, start), Filters.lte(field, end));
	}

	private List<Bson> buildForDateTime(String field, ReportSpec spec, MongoQueryBuilderEngine engine) {

		Instant[] range = queryBuilderEngine.getDateTimeRange(spec);
		if (range == null || range.length < 2) {
			log.error("DATE FILTER DEBUG | Invalid range returned | field={} | spec={}", field, spec);
			throw new IllegalStateException("Invalid date time range generated");
		}
		log.info(
				"DATE FILTER DEBUG | field={} | startUTC={} | endUTC={} | startEpoch={} | endEpoch={} | systemZone={}",
				field,
				range[0],
				range[1],
				range[0].toEpochMilli(),
				range[1].toEpochMilli(),
				ZoneId.systemDefault()
		);
		// Convert the stored field to a Date regardless of whether it's already a BSON
		// Date or stored as text (common for switch-sourced fields), so the comparison
		// still matches instead of silently returning zero rows on a type mismatch.
		Document convertedField = new Document("$convert",
				new Document("input", "$" + field)
						.append("to", "date")
						.append("onError", (Object) null)
						.append("onNull", (Object) null));
		return List.of(
				Filters.expr(new Document("$gte", List.of(convertedField, Date.from(range[0])))),
				Filters.expr(new Document("$lt", List.of(convertedField, Date.from(range[1]))))
		);
	}
}
