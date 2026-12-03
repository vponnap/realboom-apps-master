package com.railcab.reports.datasources.mongo.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;

import org.bson.Document;
import org.bson.conversions.Bson;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.railcab.reports.constants.EnumHelper.ReportFrequencyEnum;
import com.railcab.reports.persistence.EmbeddedDatabases;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.reportsconfig.model.SearchFilterRequest;

class MongoQueryBuilderEngineFiltersTest {

    private static final String DB = "query_engine_test";
    private static MongoClient client;
    private static String uri;

    private final MongoQueryBuilderEngine engine = new MongoQueryBuilderEngine();

    @BeforeAll
    static void connect() {
        uri = EmbeddedDatabases.mongoUri() + "/" + DB;
        client = MongoClients.create(uri);
        client.getDatabase(DB).drop();
        client.getDatabase(DB).getCollection("docs").insertMany(List.of(
                new Document("_id", 1).append("name", "a").append("address", new Document("city", "X").append("zip", "1")),
                new Document("_id", 2).append("name", "b").append("items", List.of(new Document("sku", "s1"), "plain")),
                new Document("_id", 3).append("_class", "x.Y").append("name", "c")));
    }

    @AfterAll
    static void close() {
        client.getDatabase(DB).drop();
        client.close();
    }

    private static SearchFilterRequest filter(String field, String value, String type, String operator) {
        SearchFilterRequest f = new SearchFilterRequest();
        f.setFieldName(field);
        f.setFieldValue(value);
        f.setFieldType(type);
        f.setOperator(operator);
        return f;
    }

    private static String json(Bson bson) {
        return bson.toBsonDocument().toJson();
    }

    private String query(String field, String value, String type, String operator) {
        return json(engine.buildQuery(List.of(filter(field, value, type, operator))));
    }

    // ------------------------------------------------------------------ database reads

    @Test
    void latestRecordsListCollectionsAndFieldsReadFromTheDatabase() {
        assertThat(engine.getLatestRecords(client, DB, "docs")).hasSize(3);
        assertThat(engine.listCollections(client, uri)).contains("docs");
        assertThat(engine.getFields(client, DB, "docs", 10)).containsExactlyInAnyOrder("name", "address_city",
                "address_zip", "items_sku", "items");
    }

    // ------------------------------------------------------------------ query building

    @Test
    void noFiltersOrOnlyInvalidFiltersMatchEverything() {
        assertThat(engine.buildQuery(null)).isEqualTo(new Document());
        assertThat(engine.buildQuery(List.of())).isEqualTo(new Document());
        assertThat(engine.buildQuery(List.of(filter(null, "v", "STRING", "EQ"), filter("f", " ", "STRING", "EQ"),
                filter("", "v", "STRING", "EQ"), filter("f", null, "STRING", "EQ")))).isEqualTo(new Document());
        assertThat(engine.buildQuery(List.of(filter("f", "bad", "INTEGER", "EQ")))).isEqualTo(new Document());
    }

    @Test
    void stringOperatorsMapToTheMatchingMongoOperators() {
        assertThat(query("f", "v", "STRING", null)).contains("\"f\": \"v\"");
        assertThat(query("f", "v", "STRING", "NE")).contains("$ne");
        assertThat(query("f", "v", "STRING", "LIKE")).contains("$regularExpression").contains("v");
        assertThat(query("f", "v", "STRING", "STARTS_WITH")).contains("^v");
        assertThat(query("f", "v", "STRING", "ENDS_WITH")).contains("v$");
        assertThat(query("f", "a,b", "STRING", "IN")).contains("$in");
        assertThat(query("f", "a,b", "STRING", "NOT_IN")).contains("$nin");
        assertThat(query("f", "v", "STRING", "IS_NULL")).contains("null");
        assertThat(query("f", "v", "STRING", "IS_NOT_NULL")).contains("$ne");
        assertThat(query("f", "v", "STRING", "GT")).contains("$gt");
        assertThat(query("f", "v", "STRING", "GTE")).contains("$gte");
        assertThat(query("f", "v", "STRING", "LT")).contains("$lt");
        assertThat(query("f", "v", "STRING", "LTE")).contains("$lte");
        assertThat(engine.buildQuery(List.of(filter("f", "v", "STRING", "BOGUS")))).isEqualTo(new Document());
    }

    @Test
    void aDateGroupedStringFilterKeepsOnlyTheDatePart() {
        SearchFilterRequest f = filter("created", "2026-03-04T10:15:00Z", "STRING", "EQ");
        f.setDateGroup(true);

        assertThat(json(engine.buildQuery(List.of(f)))).contains("2026-03-04").doesNotContain("T10");
    }

    @Test
    void integerDecimalBooleanTimeAndDateFiltersBuildTypedCriteria() {
        for (String op : List.of("EQ", "NE", "GT", "GTE", "LT", "LTE")) {
            assertThat(query("n", "5", "INTEGER", op)).contains("5");
            assertThat(query("n", "5.5", "DECIMAL", op)).contains("$convert").contains("decimal");
            assertThat(query("t", "10:00", "TIME", op.equals("NE") ? "EQ" : op)).contains("10:00");
        }
        assertThat(query("b", "true", "BOOLEAN", "EQ")).contains("true");
        assertThat(query("b", "x", "BOOLEAN", "IS_NULL")).contains("null");
        assertThat(query("b", "x", "BOOLEAN", "IS_NOT_NULL")).contains("$ne");
        assertThat(query("d", "2026-01-02", "DATE", "EQ")).contains("d");
        for (String op : List.of("GT", "GTE", "LT", "LTE")) {
            assertThat(query("d", "2026-01-02", "DATE", op)).contains("$convert").contains("date");
        }
    }

    @Test
    void unsupportedOperatorsAndTypesAreSkipped() {
        for (String[] bad : new String[][] { { "5", "INTEGER", "LIKE" }, { "5", "DECIMAL", "LIKE" },
                { "true", "BOOLEAN", "GT" }, { "2026-01-01", "DATE", "LIKE" }, { "10:00", "TIME", "LIKE" },
                { "2026-01-01T00:00:00Z", "DATETIME", "LIKE" }, { "x", "UNKNOWN", "EQ" }, { "notadate", "DATE", "EQ" } }) {
            assertThat(engine.buildQuery(List.of(filter("f", bad[0], bad[1], bad[2])))).isEqualTo(new Document());
        }
    }

    @Test
    void dateTimeFiltersUseMinuteOrDayWindowsAndBoundaries() {
        assertThat(query("ts", "2026-03-04T10:15:00Z", "DATETIME", "EQ")).contains("$and").contains("$gte").contains("$lt");
        SearchFilterRequest day = filter("ts", "2026-03-04", "DATETIME", "EQ");
        day.setDateGroup(true);
        assertThat(json(engine.buildQuery(List.of(day)))).contains("$and");
        for (String op : List.of("GT", "GTE", "LT", "LTE")) {
            assertThat(query("ts", "2026-03-04T10:15:00Z", "DATETIME", op)).contains("$convert");
        }
        day.setOperator("GT");
        assertThat(json(engine.buildQuery(List.of(day)))).contains("$gt");
        assertThat(engine.buildQuery(List.of(filter("ts", "garbage", "DATETIME", "EQ")))).isEqualTo(new Document());
        assertThat(engine.buildQuery(List.of(filter("ts", "garbage", "DATETIME", "GT")))).isEqualTo(new Document());
    }

    @Test
    void filtersAreCombinedWithAndByDefaultAndOrWhenAsked() {
        SearchFilterRequest first = filter("a", "1", "STRING", "EQ");
        SearchFilterRequest second = filter("b", "2", "STRING", "EQ");
        SearchFilterRequest third = filter("c", "3", "STRING", "EQ");
        third.setCondition("or");

        String combined = json(engine.buildQuery(List.of(first, second, third)));

        assertThat(combined).contains("$or").contains("$and");
        assertThat(json(engine.buildQuery(List.of(first, second)))).contains("$and").doesNotContain("$or");
    }

    // ------------------------------------------------------------------ date ranges

    private static ReportSpec spec(ReportFrequencyEnum frequency) {
        ReportSpec s = new ReportSpec();
        s.setReportFrequency(frequency);
        return s;
    }

    @Test
    void frequencyRangesCoverYesterdayLastWeekAndLastMonth() {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        LocalDate[] daily = engine.getDateRange(spec(ReportFrequencyEnum.DAILY));
        assertThat(daily).containsExactly(today.minusDays(1), today.minusDays(1));

        LocalDate[] weekly = engine.getDateRange(spec(ReportFrequencyEnum.WEEKLY));
        assertThat(weekly[0]).isBeforeOrEqualTo(weekly[1]);
        assertThat(weekly[1]).isBeforeOrEqualTo(today);

        LocalDate[] monthly = engine.getDateRange(spec(ReportFrequencyEnum.MONTHLY));
        LocalDate lastMonth = LocalDate.now().minusMonths(1);
        assertThat(monthly[0]).isEqualTo(lastMonth.withDayOfMonth(1));
        assertThat(monthly[1]).isEqualTo(lastMonth.withDayOfMonth(lastMonth.lengthOfMonth()));

        assertThatThrownBy(() -> engine.getDateRange(spec(ReportFrequencyEnum.CUSTOM)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void dateRangesAsInstantsAndMongoDates() {
        ReportSpec custom = spec(ReportFrequencyEnum.DAILY);
        custom.setCustomFromDate(LocalDate.of(2026, 2, 1));
        custom.setCustomToDate(LocalDate.of(2026, 2, 3));

        Instant[] instants = engine.getDateTimeRange(custom);
        assertThat(instants[0]).isEqualTo(Instant.parse("2026-02-01T00:00:00Z"));
        assertThat(instants[1]).isEqualTo(Instant.parse("2026-02-04T00:00:00Z"));

        Date[] dates = engine.getDateRangeForMongoDate(custom);
        assertThat(dates[0].toInstant()).isEqualTo(Instant.parse("2026-02-01T00:00:00Z"));
        assertThat(dates[1].toInstant()).isAfter(Instant.parse("2026-02-03T23:59:59Z"));

        for (ReportFrequencyEnum f : List.of(ReportFrequencyEnum.DAILY, ReportFrequencyEnum.WEEKLY,
                ReportFrequencyEnum.MONTHLY)) {
            Date[] range = engine.getDateRangeForMongoDate(spec(f));
            assertThat(range[0]).isBeforeOrEqualTo(range[1]);
        }
        assertThatThrownBy(() -> engine.getDateRangeForMongoDate(spec(ReportFrequencyEnum.CUSTOM)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void anInvertedExecutionRangeIsRejected() {
        ReportSpec inverted = spec(ReportFrequencyEnum.DAILY);
        inverted.setManualFromDate(LocalDate.of(2026, 3, 1));
        inverted.setManualToDate(LocalDate.of(2026, 2, 1));

        assertThatThrownBy(() -> engine.getDateRange(inverted)).isInstanceOf(IllegalArgumentException.class);
    }
}
