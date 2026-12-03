package com.railcab.reports.datasources.mongo.query;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.bson.Document;
import org.bson.conversions.Bson;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Component;

import com.mongodb.ConnectionString;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.MongoIterable;
import com.mongodb.client.model.Filters;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.reportsconfig.model.SearchFilterRequest;

import lombok.extern.slf4j.Slf4j;

@Component
@Slf4j
public class MongoQueryBuilderEngine {

	public List<Map<String, Object>> getLatestRecords(MongoClient client, String dbName, String collectionName) {
		MongoDatabase database = client.getDatabase(dbName);
		MongoCollection<Document> collection = database.getCollection(collectionName);
		List<Document> latestDocs = collection.find().limit(22000).into(new ArrayList<>());
		List<Map<String, Object>> result = new ArrayList<>();
		for (Document doc : latestDocs) {
			Map<String, Object> map = new HashMap<>();
			doc.forEach(map::put);
			result.add(map);
		}
		return result;
	}

	public List<String> listCollections(MongoClient client, String uri) {
		String dbName = new ConnectionString(uri).getDatabase();
		MongoIterable<String> colls = client.getDatabase(dbName).listCollectionNames();
		List<String> result = new ArrayList<>();
		colls.forEach(result::add);
		return result;
	}

	public List<String> getFields(MongoClient client, String databaseName, String collectionName, int sampleSize) {
		MongoCollection<Document> collection = client.getDatabase(databaseName).getCollection(collectionName);
		Set<String> fields = new LinkedHashSet<>(); // avoids duplicates and preserves order
		collection.find().batchSize(500)
				.limit(50000) .forEach(doc -> fields.addAll(flattenKeys(doc)));
		return new ArrayList<>(fields);
	}

	private List<String> flattenKeys(Document doc) {
		return flattenKeys(ReportsConstants.EMPTY_STRING, doc);
	}

	private List<String> flattenKeys(String parentPath, Document doc) {
		List<String> keys = new ArrayList<>();
		for (Map.Entry<String, Object> entry : doc.entrySet()) {
			String rawKey = parentPath.isEmpty() ? entry.getKey()
					: parentPath + ReportsConstants.DOT + entry.getKey();
			Object value = entry.getValue();
			// Skip system fields
			if (rawKey.equals(ReportsConstants.MONGO_ID_FIELD)
					|| rawKey.equals(ReportsConstants.MONGO_CLASS_FIELD)) {
				continue;
			}
			// Apply formatting
			String formattedKey = rawKey.replace(ReportsConstants.DOT, ReportsConstants.UNDERSCORE);
			if (value instanceof Document) {
				keys.addAll(flattenKeys(rawKey, (Document) value));
			} else if (value instanceof List<?> list) {
                for (Object item : list) {
					if (item instanceof Document) {
						keys.addAll(flattenKeys(rawKey, (Document) item));
					}
				}
				keys.add(formattedKey);
			} else {
				keys.add(formattedKey);
			}
		}
		return keys;
	}

	/**
	 * Builds a single {@link Criteria} object for the given filter parameters.
	 *
	 * <p>
	 * Supported field types:
	 * <ul>
	 * <li><b>string</b> → exact string match using {@code is(value)}</li>
	 * <li><b>number</b> → parsed numeric match; throws exception on invalid
	 * number</li>
	 * <li><b>boolean</b> → parsed boolean match</li>
	 * <li><b>date</b> → simple exact string match OR range match (see helper)</li>
	 * </ul>
	 *
	 * <p>
	 * This method logs:
	 * <ul>
	 * <li>field name</li>
	 * <li>raw input value</li>
	 * <li>detected field type</li>
	 * <li>generated JSON criteria</li>
	 * </ul>
	 *
	 //* @param field      The field to filter on
	 //* @param value      The filter value (string form)
	// * @param type       The field type ("string", "number", "boolean", "date")
	 //* @param allFilters Full list of filters (reserved for extended logic)
	 * @return The generated Criteria or null if unsupported
	 */
	public Bson buildQuery(List<SearchFilterRequest> filters) {
		log.info(ReportsConstants.LOG_MONGO_BUILD_START);
		if (filters == null || filters.isEmpty()) {
			log.info(ReportsConstants.LOG_MONGO_NO_FILTERS);
			return new Document();
		}
		Bson currentCriteria = null;
		for (int i = 0; i < filters.size(); i++) {
			SearchFilterRequest filter = filters.get(i);
			String field = filter.getFieldName();
			String value = filter.getFieldValue();
			String type = filter.getFieldType();
			String condition = filter.getCondition(); // AND / OR
			// Skip invalid filters
			if (field == null || field.isBlank() || value == null || value.isBlank()) {
				log.warn(ReportsConstants.LOG_MONGO_SKIP_INVALID_FILTER, i);
				continue;
			}
			// Build BSON for single filter
			Bson filterCriteria;
			try {
				filterCriteria = buildBsonCriteria(filter);
			} catch (Exception ex) {
				log.error(ReportsConstants.LOG_MONGO_BUILD_BSON_FAILED, filter, ex);
				continue;
			}
			// First valid filter
			if (currentCriteria == null) {
				currentCriteria = filterCriteria;
				log.info(ReportsConstants.LOG_MONGO_INITIAL_CRITERIA, currentCriteria.toBsonDocument().toJson());
				continue;
			}
			// Combine using condition (default AND)
			if (ReportsConstants.FILTER_CONDITION_OR.equalsIgnoreCase(condition)) {
				currentCriteria = Filters.or(currentCriteria, filterCriteria);
			} else {
				currentCriteria = Filters.and(currentCriteria, filterCriteria);
			}
			log.info(ReportsConstants.LOG_MONGO_COMBINED_CRITERIA, i, currentCriteria.toBsonDocument().toJson());
		}
		if (currentCriteria == null) {
			log.warn(ReportsConstants.LOG_MONGO_NO_VALID_FILTERS);
			return new Document();
		}
		log.info(ReportsConstants.LOG_MONGO_FINAL_QUERY, currentCriteria.toBsonDocument().toJson());
		log.info(ReportsConstants.LOG_MONGO_BUILD_END);
		log.info("FINAL MONGO QUERY JSON = {}",
				currentCriteria == null
						? "NULL"
						: currentCriteria.toBsonDocument().toJson());
		return currentCriteria;
	}

	private Bson buildBsonCriteria(SearchFilterRequest filter) {
		log.info("FILTER RECEIVED | field={} | value={} | type={} | dateGroup={}",
				filter.getFieldName(),
				filter.getFieldValue(),
				filter.getFieldType(),
				filter.isDateGroup());

		String field = filter.getFieldName();
		String operator = filter.getOperator();
		String type = filter.getFieldType();
		String value = filter.getFieldValue();

		if (operator == null || operator.isBlank()) {
			operator = ReportsConstants.FILTER_OPERATOR_EQ;
		}

		return switch (type) {

			/* ===================== STRING ===================== */
			case ReportsConstants.FILTER_TYPE_STRING -> {
				String v = value;

				// Normalize ISO date if dateGroup
				if (filter.isDateGroup() && v != null && v.contains("T")) {
					v = v.substring(0, 10);  // yyyy-MM-dd
				}

				yield switch (operator) {
					case ReportsConstants.FILTER_OPERATOR_EQ -> Filters.eq(field, v);
					case ReportsConstants.FILTER_OPERATOR_NE -> Filters.ne(field, v);
					case ReportsConstants.FILTER_OPERATOR_LIKE ->
							Filters.regex(field, v, ReportsConstants.REGEX_CASE_INSENSITIVE);
					case ReportsConstants.FILTER_OPERATOR_STARTS_WITH ->
							Filters.regex(field, "^" + v, ReportsConstants.REGEX_CASE_INSENSITIVE);
					case ReportsConstants.FILTER_OPERATOR_ENDS_WITH ->
							Filters.regex(field, v + "$", ReportsConstants.REGEX_CASE_INSENSITIVE);
					case ReportsConstants.FILTER_OPERATOR_IN -> Filters.in(field, v.split(","));
					case ReportsConstants.FILTER_OPERATOR_NOT_IN -> Filters.nin(field, v.split(","));
					case ReportsConstants.FILTER_OPERATOR_IS_NULL -> Filters.eq(field, null);
					case ReportsConstants.FILTER_OPERATOR_IS_NOT_NULL -> Filters.ne(field, null);
					// Plain string comparison works for date-tagged STRING filters (yyyy-MM-dd sorts
					// lexicographically the same as chronologically) -- same technique already used
					// for the default report date range in MongoDateFilterBuilder.buildForString.
					case ReportsConstants.FILTER_OPERATOR_GT -> Filters.gt(field, v);
					case ReportsConstants.FILTER_OPERATOR_GTE -> Filters.gte(field, v);
					case ReportsConstants.FILTER_OPERATOR_LT -> Filters.lt(field, v);
					case ReportsConstants.FILTER_OPERATOR_LTE -> Filters.lte(field, v);
					default -> throw new IllegalArgumentException("Unsupported operator: " + operator);
				};
			}

			/* ===================== INTEGER ===================== */
			case ReportsConstants.FILTER_TYPE_INTEGER -> {
				Long v = Long.parseLong(value);
				yield switch (operator) {
					case ReportsConstants.FILTER_OPERATOR_EQ -> Filters.eq(field, v);
					case ReportsConstants.FILTER_OPERATOR_NE -> Filters.ne(field, v);
					case ReportsConstants.FILTER_OPERATOR_GT -> Filters.gt(field, v);
					case ReportsConstants.FILTER_OPERATOR_GTE -> Filters.gte(field, v);
					case ReportsConstants.FILTER_OPERATOR_LT -> Filters.lt(field, v);
					case ReportsConstants.FILTER_OPERATOR_LTE -> Filters.lte(field, v);
//			case "BETWEEN" ->
//				Filters.and(Filters.gte(field, Long.parseLong(value)), Filters.lte(field, Long.parseLong(endValue)));
					default ->
							throw new IllegalArgumentException(ReportsConstants.ERR_MONGO_UNSUPPORTED_OP_INTEGER + operator);
				};
			}


			/* ===================== DECIMAL ===================== */
			/* ===================== DECIMAL (GENERIC & SAFE) ===================== */
			case ReportsConstants.FILTER_TYPE_DECIMAL -> {
				BigDecimal v = new BigDecimal(value);

				String fieldRef = ReportsConstants.MONGO_EXPR_PREFIX + field;
				// Safe conversion: documents where the field is missing/blank/non-numeric convert
				// to null instead of throwing and aborting the entire query for every document.
				Document convertedField = new Document("$convert",
						new Document("input", fieldRef)
								.append("to", "decimal")
								.append("onError", (Object) null)
								.append("onNull", (Object) null));

				yield switch (operator) {

					case ReportsConstants.FILTER_OPERATOR_EQ ->
							Filters.expr(new Document(ReportsConstants.MONGO_EXPR_EQ, List.of(convertedField, v)));

					case ReportsConstants.FILTER_OPERATOR_NE ->
							Filters.expr(new Document(ReportsConstants.MONGO_EXPR_NE, List.of(convertedField, v)));

					case ReportsConstants.FILTER_OPERATOR_GT ->
							Filters.expr(new Document(ReportsConstants.MONGO_EXPR_GT, List.of(convertedField, v)));

					case ReportsConstants.FILTER_OPERATOR_GTE ->
							Filters.expr(new Document(ReportsConstants.MONGO_EXPR_GTE, List.of(convertedField, v)));

					case ReportsConstants.FILTER_OPERATOR_LT ->
							Filters.expr(new Document(ReportsConstants.MONGO_EXPR_LT, List.of(convertedField, v)));

					case ReportsConstants.FILTER_OPERATOR_LTE ->
							Filters.expr(new Document(ReportsConstants.MONGO_EXPR_LTE, List.of(convertedField, v)));


					default ->
							throw new IllegalArgumentException(ReportsConstants.ERR_MONGO_UNSUPPORTED_OP_DECIMAL + operator);
				};
			}

			/* ===================== BOOLEAN ===================== */
			case ReportsConstants.FILTER_TYPE_BOOLEAN -> switch (operator) {
				case ReportsConstants.FILTER_OPERATOR_EQ -> Filters.eq(field, Boolean.parseBoolean(value));
				case ReportsConstants.FILTER_OPERATOR_IS_NULL -> Filters.eq(field, null);
				case ReportsConstants.FILTER_OPERATOR_IS_NOT_NULL -> Filters.ne(field, null);
				default ->
						throw new IllegalArgumentException(ReportsConstants.ERR_MONGO_UNSUPPORTED_OP_BOOLEAN + operator);
			};

			/* ===================== DATE ===================== */
			case ReportsConstants.FILTER_TYPE_DATE -> {
				LocalDate d = LocalDate.parse(value);
				if (ReportsConstants.FILTER_OPERATOR_EQ.equals(operator)) {
					yield Filters.eq(field, d);
				}
				// GT/GTE/LT/LTE compare via $convert so this matches whether the field is stored
				// as a real BSON date or as a date string (Mongo's $convert parses common ISO
				// date strings) -- a raw Filters.gt/lt(field, LocalDate) never matches either,
				// since the driver has no codec for java.time.LocalDate.
				String mongoOp = switch (operator) {
					case ReportsConstants.FILTER_OPERATOR_GT -> ReportsConstants.MONGO_EXPR_GT;
					case ReportsConstants.FILTER_OPERATOR_GTE -> ReportsConstants.MONGO_EXPR_GTE;
					case ReportsConstants.FILTER_OPERATOR_LT -> ReportsConstants.MONGO_EXPR_LT;
					case ReportsConstants.FILTER_OPERATOR_LTE -> ReportsConstants.MONGO_EXPR_LTE;
					default ->
							throw new IllegalArgumentException(ReportsConstants.ERR_MONGO_UNSUPPORTED_OP_DATE + operator);
				};
				Document convertedDateField = new Document("$convert",
						new Document("input", ReportsConstants.MONGO_EXPR_PREFIX + field)
								.append("to", "date")
								.append("onError", (Object) null)
								.append("onNull", (Object) null));
				Date dateBound = Date.from(d.atStartOfDay(ZoneOffset.UTC).toInstant());
				yield Filters.expr(new Document(mongoOp, List.of(convertedDateField, dateBound)));
			}

			/* ===================== DATE RANGE ===================== */

			/* ===================== TIME ===================== */
			case ReportsConstants.FILTER_TYPE_TIME -> switch (operator) {
				case ReportsConstants.FILTER_OPERATOR_EQ -> Filters.eq(field, value); // HH:mm
				case ReportsConstants.FILTER_OPERATOR_GT -> Filters.gt(field, value);
				case ReportsConstants.FILTER_OPERATOR_GTE -> Filters.gte(field, value);
				case ReportsConstants.FILTER_OPERATOR_LT -> Filters.lt(field, value);
				case ReportsConstants.FILTER_OPERATOR_LTE -> Filters.lte(field, value);
				default ->
						throw new IllegalArgumentException(ReportsConstants.ERR_MONGO_UNSUPPORTED_OP_TIME + operator);
			};

			/* ===================== DATETIME ===================== */
//		case ReportsConstants.FILTER_TYPE_DATETIME -> {
//			LocalDateTime dt = LocalDateTime.parse(value);
//			yield switch (operator) {
//			case ReportsConstants.FILTER_OPERATOR_EQ -> Filters.eq(field, dt);
//			case ReportsConstants.FILTER_OPERATOR_GT -> Filters.gt(field, dt);
//			case ReportsConstants.FILTER_OPERATOR_LT -> Filters.lt(field, dt);
//			default -> throw new IllegalArgumentException(ReportsConstants.ERR_MONGO_UNSUPPORTED_OP_DATETIME + operator);
//			};
//		}

			/* ===================== DATETIME ===================== */
			case ReportsConstants.FILTER_TYPE_DATETIME -> {

				if (value == null || value.isBlank()) {
					throw new IllegalArgumentException("DATETIME value cannot be empty");
				}

				try {
					// Convert the stored field to a Date regardless of whether it's already a BSON
					// Date or stored as text (common for switch-sourced fields), so the comparison
					// still matches instead of silently returning zero rows on a type mismatch.
					String fieldRef = ReportsConstants.MONGO_EXPR_PREFIX + field;
					Document convertedField = new Document("$convert",
							new Document("input", fieldRef)
									.append("to", "date")
									.append("onError", (Object) null)
									.append("onNull", (Object) null));

					if (ReportsConstants.FILTER_OPERATOR_EQ.equals(operator)) {
						Instant start;
						Instant end;

						// 🔹 If full-day grouping explicitly requested
						if (Boolean.TRUE.equals(filter.isDateGroup()) && value.length() == 10) {

							LocalDate date = LocalDate.parse(value);

							start = date.atStartOfDay(ZoneOffset.UTC).toInstant();
							end = date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();

						} else {

							// 🔹 Exact minute filtering
							Instant instant = Instant.parse(value);
							start = instant;
							end = start.plusSeconds(60);
						}

						yield Filters.expr(new Document("$and", List.of(
								new Document(ReportsConstants.MONGO_EXPR_GTE, List.of(convertedField, Date.from(start))),
								new Document(ReportsConstants.MONGO_EXPR_LT, List.of(convertedField, Date.from(end)))
						)));
					}

					// GT/GTE/LT/LTE compare against a single boundary instant -- start-of-day when
					// a bare date (yyyy-MM-dd) is grouped, otherwise the exact parsed instant.
					Instant bound = (Boolean.TRUE.equals(filter.isDateGroup()) && value.length() == 10)
							? LocalDate.parse(value).atStartOfDay(ZoneOffset.UTC).toInstant()
							: Instant.parse(value);
					String mongoOp = switch (operator) {
						case ReportsConstants.FILTER_OPERATOR_GT -> ReportsConstants.MONGO_EXPR_GT;
						case ReportsConstants.FILTER_OPERATOR_GTE -> ReportsConstants.MONGO_EXPR_GTE;
						case ReportsConstants.FILTER_OPERATOR_LT -> ReportsConstants.MONGO_EXPR_LT;
						case ReportsConstants.FILTER_OPERATOR_LTE -> ReportsConstants.MONGO_EXPR_LTE;
						default -> throw new IllegalArgumentException(
								ReportsConstants.ERR_MONGO_UNSUPPORTED_OP_DATETIME + operator);
					};
					yield Filters.expr(new Document(mongoOp, List.of(convertedField, Date.from(bound))));

				} catch (IllegalArgumentException iae) {
					throw iae;
				} catch (Exception e) {
					throw new RuntimeException("Invalid DATETIME filter value: " + value);
				}
			}
			default -> throw new IllegalArgumentException(
					ReportsConstants.ERR_MONGO_UNSUPPORTED_FIELD_TYPE + type
			);
		};
	}

	/**
	 * Builds an inclusive date range criterion for a given date string.
	 *
	 * <p>
	 * Example: For input <b>2025-12-01</b>, this returns:
	 * 
	 * <pre>
	 * field >= 2025-12-01T00:00:00
	 * field <  2025-12-02T00:00:00
	 * </pre>
	 *
	 * This is particularly useful for scenarios where date fields in MongoDB
	 * contain full timestamps, and the filter should match the entire day.
	 *
	 * //@param field The date field name in MongoDB
	 * //@param value The date in ISO format (yyyy-MM-dd)
	 * @return A Criteria object representing the date range
	 */
	public Date[] getDateRangeForMongoDate(ReportSpec spec) {
		LocalDate[] executionRange = resolveExecutionDateRange(spec);
		if (executionRange != null) {
			Date startDate = Date.from(executionRange[0].atStartOfDay(ZoneOffset.UTC).toInstant());
			Date endDate = Date.from(executionRange[1].atTime(LocalTime.MAX).atZone(ZoneOffset.UTC).toInstant());
			return new Date[] { startDate, endDate };
		}
		LocalDate today = LocalDate.now(ZoneOffset.UTC);
		LocalDate start;
		LocalDate end;
		switch (spec.getReportFrequency()) {
		case DAILY:
			start = today.minusDays(1);
			end = start;
			break;
		case WEEKLY:
			LocalDate[] weekRange = getStartEndForCustomWeek(today.minusDays(7));
			start = weekRange[0];
			end = weekRange[1];
			log.info(ReportsConstants.LOG_MONGO_PREV_WEEK, start, end);
			break;
		case MONTHLY:
			LocalDate[] monthly = getMonthlyRange();
			start = monthly[0];
			end = monthly[1];
			log.info(ReportsConstants.LOG_MONGO_MONTHLY_RANGE, start, end);
			break;
		default:
			throw new IllegalArgumentException(ReportsConstants.ERR_MONGO_UNSUPPORTED_FREQUENCY_PREFIX + spec.getReportFrequency());
		}
		// Convert to Mongo-compatible Date (UTC)
		Date startDate = Date.from(start.atStartOfDay(ZoneOffset.UTC).toInstant());
		Date endDate = Date.from(end.atTime(LocalTime.MAX).atZone(ZoneOffset.UTC).toInstant());
		return new Date[] { startDate, endDate };
	}

	private LocalDate[] getMonthlyRange() {
		LocalDate today = LocalDate.now();
		LocalDate lastMonth = today.minusMonths(1);
		LocalDate start = lastMonth.withDayOfMonth(1);
		LocalDate end = lastMonth.withDayOfMonth(lastMonth.lengthOfMonth());
		return new LocalDate[] { start, end };
	}

	private int getCustomWeek(LocalDate date) {
		int day = date.getDayOfMonth();
		if (day >= 1 && day <= 7)
			return 1;
		if (day >= 8 && day <= 14)
			return 2;
		if (day >= 15 && day <= 21)
			return 3;
		if (day >= 22 && day <= 28)
			return 4;
		return 5;
	}

	private LocalDate[] getStartEndForCustomWeek(LocalDate date) {
		int week = getCustomWeek(date);
		int month = date.getMonthValue();
		int year = date.getYear();
		switch (week) {
		case 1:
			return new LocalDate[] { LocalDate.of(year, month, 1), LocalDate.of(year, month, 7) };
		case 2:
			return new LocalDate[] { LocalDate.of(year, month, 8), LocalDate.of(year, month, 14) };
		case 3:
			return new LocalDate[] { LocalDate.of(year, month, 15), LocalDate.of(year, month, 21) };
		case 4:
			return new LocalDate[] { LocalDate.of(year, month, 22), LocalDate.of(year, month, 28) };
		case 5:
			LocalDate lastDay = date.with(TemporalAdjusters.lastDayOfMonth());
			return new LocalDate[] { LocalDate.of(year, month, 29), lastDay };
		default:
			throw new IllegalArgumentException(ReportsConstants.ERR_MONGO_INVALID_WEEK);
		}
	}

	public LocalDate[] getDateRange(ReportSpec spec) {
		LocalDate[] executionRange = resolveExecutionDateRange(spec);
		if (executionRange != null) {
			return executionRange;
		}
		LocalDate today = LocalDate.now(ZoneOffset.UTC);
		return switch (spec.getReportFrequency()) {
		case DAILY -> new LocalDate[] { today.minusDays(1), today.minusDays(1) };
		case WEEKLY -> getStartEndForCustomWeek(today.minusDays(7));
		case MONTHLY -> getMonthlyRange();
		default -> throw new IllegalArgumentException(ReportsConstants.ERR_MONGO_UNSUPPORTED_FREQUENCY);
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

	public Instant[] getDateTimeRange(ReportSpec spec) {
		LocalDate[] dates = getDateRange(spec);
		Instant start = dates[0].atStartOfDay(ZoneOffset.UTC).toInstant();
		Instant end = dates[1].plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
		return new Instant[] { start, end };
	}

}
