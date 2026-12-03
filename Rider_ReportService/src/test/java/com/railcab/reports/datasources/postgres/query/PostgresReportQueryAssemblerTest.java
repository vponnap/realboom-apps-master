package com.railcab.reports.datasources.postgres.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.railcab.reports.constants.EnumHelper.JoinType;
import com.railcab.reports.constants.EnumHelper.ReportFrequencyEnum;
import com.railcab.reports.setup.reportsconfig.model.JoinConfig;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.reportsconfig.model.SearchFilterRequest;

class PostgresReportQueryAssemblerTest {

    private final PostgresReportQueryAssembler assembler = new PostgresReportQueryAssembler(new PostgresQueryBuilderEngine());

    private static Map<String, String> columns(String... names) {
        Map<String, String> m = new LinkedHashMap<>();
        for (String n : names) {
            m.put(n, n.toUpperCase());
        }
        return m;
    }

    private static SearchFilterRequest filter(String field, String value) {
        SearchFilterRequest f = new SearchFilterRequest();
        f.setFieldName(field);
        f.setFieldType("STRING");
        f.setOperator("EQ");
        f.setFieldValue(value);
        return f;
    }

    @Test
    void selectsAllColumnsWhenNoneAreConfigured() {
        PostgresStatement s = assembler.buildSelect("public", "orders", new ReportSpec(), null, 10);

        assertThat(s.sql()).isEqualTo("SELECT * FROM \"public\".\"orders\" LIMIT 10");
        assertThat(s.params()).isEmpty();
    }

    @Test
    void nullSpecSelectsEverything() {
        assertThat(assembler.buildSelect("public", "orders", null, null, 5).sql())
                .isEqualTo("SELECT * FROM \"public\".\"orders\" LIMIT 5");
    }

    @Test
    void customisedColumnsAreProjectedUsingTheKeyAsLabel() {
        ReportSpec spec = new ReportSpec();
        spec.setCustomizedHeaderColumns(columns("id", "address.city"));

        PostgresStatement s = assembler.buildSelect("sales", "orders", spec, null, 10);

        assertThat(s.sql()).startsWith("SELECT \"id\" AS \"id\",\"address_city\" AS \"address_city\" FROM \"sales\".\"orders\"");
    }

    @Test
    void plainHeaderColumnsAreUsedWhenThereAreNoCustomisedOnes() {
        ReportSpec spec = new ReportSpec();
        spec.setHeaderColumns(Arrays.asList("a", " ", null, "b"));

        assertThat(assembler.buildSelect("public", "t", spec, null, 1).sql())
                .startsWith("SELECT \"a\" AS \"a\",\"b\" AS \"b\" FROM");
    }

    @Test
    void multiCollectionReportsUseTheirOwnColumnsAndDateField() {
        ReportSpec spec = new ReportSpec();
        spec.setMultiCollection(true);
        spec.setMultiCollectionCustomizedHeaderColumns(Map.of("t1", columns("x")));
        spec.setMultiCollectionHeaderColumns(Map.of("t2", columns("y")));
        spec.setMultiCollectionDateFieldName(Map.of("t1", "created"));
        spec.setReportFrequency(ReportFrequencyEnum.DAILY);

        PostgresStatement t1 = assembler.buildSelect("public", "t1", spec, null, 1);
        PostgresStatement t2 = assembler.buildSelect("public", "t2", spec, null, 1);

        assertThat(t1.sql()).startsWith("SELECT \"x\" AS \"x\" FROM").contains("\"created\" >= CURRENT_DATE");
        assertThat(t2.sql()).startsWith("SELECT \"y\" AS \"y\" FROM").doesNotContain("CURRENT_DATE");
    }

    @Test
    void frequencyWindows() {
        ReportSpec spec = new ReportSpec();
        spec.setDateFieldName("created");

        spec.setReportFrequency(ReportFrequencyEnum.DAILY);
        assertThat(assembler.buildCount("public", "t", spec, null).sql())
                .isEqualTo("SELECT COUNT(1) AS cnt FROM \"public\".\"t\" WHERE (\"created\" >= CURRENT_DATE - INTERVAL '1 day' "
                        + "AND \"created\" < CURRENT_DATE)");

        spec.setReportFrequency(ReportFrequencyEnum.WEEKLY);
        assertThat(assembler.buildCount("public", "t", spec, null).sql())
                .contains("DATE_TRUNC('week', CURRENT_DATE - INTERVAL '7 days')");

        spec.setReportFrequency(ReportFrequencyEnum.MONTHLY);
        assertThat(assembler.buildCount("public", "t", spec, null).sql())
                .contains("DATE_TRUNC('month', CURRENT_DATE - INTERVAL '1 month')");

        spec.setReportFrequency(ReportFrequencyEnum.CUSTOM);
        assertThat(assembler.buildCount("public", "t", spec, null).sql()).doesNotContain("WHERE");

        spec.setReportFrequency(null);
        assertThat(assembler.buildCount("public", "t", spec, null).sql()).doesNotContain("WHERE");
    }

    @Test
    void noDateFieldMeansNoWindow() {
        ReportSpec spec = new ReportSpec();
        spec.setReportFrequency(ReportFrequencyEnum.DAILY);

        assertThat(assembler.buildCount("public", "t", spec, null).sql()).doesNotContain("WHERE");
    }

    @Test
    void anExecutionDateRangeIsInclusiveOfTheLastDay() {
        ReportSpec spec = new ReportSpec();
        spec.setDateFieldName("created");
        spec.setCustomFromDate(LocalDate.of(2025, 1, 1));
        spec.setCustomToDate(LocalDate.of(2025, 1, 31));

        PostgresStatement s = assembler.buildCount("public", "t", spec, null);

        assertThat(s.sql()).contains("(\"created\" >= ? AND \"created\" < ?)");
        assertThat(s.params()).containsExactly(LocalDateTime.of(2025, 1, 1, 0, 0), LocalDateTime.of(2025, 2, 1, 0, 0));
    }

    @Test
    void anInvertedExecutionDateRangeIsRejected() {
        ReportSpec spec = new ReportSpec();
        spec.setDateFieldName("created");
        spec.setCustomFromDate(LocalDate.of(2025, 2, 1));
        spec.setCustomToDate(LocalDate.of(2025, 1, 1));

        assertThatThrownBy(() -> assembler.buildCount("public", "t", spec, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aUserFilterOnTheDateFieldReplacesTheAutomaticWindow() {
        ReportSpec spec = new ReportSpec();
        spec.setDateFieldName("created");
        spec.setReportFrequency(ReportFrequencyEnum.DAILY);
        spec.setFilters(List.of(filter("\"created\"", "2025-01-01")));

        assertThat(assembler.buildCount("public", "t", spec, null).sql()).doesNotContain("CURRENT_DATE");
    }

    @Test
    void userFiltersAndWindowAreCombinedWithAndAndParametersKeepTheirOrder() {
        ReportSpec spec = new ReportSpec();
        spec.setDateFieldName("created");
        spec.setCustomFromDate(LocalDate.of(2025, 1, 1));
        spec.setCustomToDate(LocalDate.of(2025, 1, 1));
        spec.setFilters(List.of(filter("status", "OK")));

        PostgresStatement s = assembler.buildCount("public", "t", spec, null);

        assertThat(s.sql()).endsWith("WHERE (\"created\" >= ? AND \"created\" < ?) AND (\"status\" = ?)");
        assertThat(s.params()).hasSize(3).last().isEqualTo("OK");
    }

    @Test
    void merchantSpecificReportsAreRestrictedToTheMerchantWithABoundValue() {
        ReportSpec spec = new ReportSpec();
        spec.setMerchantSpecific(true);

        PostgresStatement s = assembler.buildSelect("public", "t", spec, " m-1 ", 10);

        assertThat(s.sql()).contains("WHERE \"MID\" = ?");
        assertThat(s.params()).containsExactly("m-1");
    }

    @Test
    void merchantSpecificReportsWithoutAMerchantAreRejected() {
        ReportSpec spec = new ReportSpec();
        spec.setMerchantSpecific(true);

        assertThatThrownBy(() -> assembler.buildSelect("public", "t", spec, " ", 10))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void joinsAreQualifiedAndTheirColumnsResolved() {
        JoinConfig join = new JoinConfig();
        join.setFromCollection("customers");
        join.setAlias("c");
        join.setLocalField("customer_id");
        join.setForeignField("id");
        join.setJoinType(JoinType.INNER);
        ReportSpec spec = new ReportSpec();
        spec.setJoins(List.of(join));
        spec.setCustomizedHeaderColumns(columns("amount", "c.name", "customers.email", "x.unknown"));
        spec.setMerchantSpecific(true);

        PostgresStatement s = assembler.buildSelect("public", "orders", spec, "m1", 10);

        assertThat(s.sql()).isEqualTo("SELECT \"orders\".\"amount\" AS \"amount\",\"c\".\"name\" AS \"c_name\","
                + "\"c\".\"email\" AS \"customers_email\",\"orders\".\"x_unknown\" AS \"x_unknown\" "
                + "FROM \"public\".\"orders\" \"orders\" INNER JOIN \"public\".\"customers\" \"c\" ON "
                + "\"orders\".\"customer_id\" = \"c\".\"id\" WHERE \"orders\".\"MID\" = ? LIMIT 10");
    }

    @Test
    void leftJoinIsTheDefaultAndJoinDateFieldsGetTheReportingWindow() {
        JoinConfig join = new JoinConfig();
        join.setFromCollection("payments");
        join.setLocalField("id");
        join.setForeignField("order_id");
        join.setJoinDateField("paid_at");
        ReportSpec spec = new ReportSpec();
        spec.setJoins(List.of(join));
        spec.setReportFrequency(ReportFrequencyEnum.DAILY);
        spec.setDateFieldName("created");

        PostgresStatement s = assembler.buildCount("public", "orders", spec, null);

        assertThat(s.sql()).contains("LEFT JOIN \"public\".\"payments\" \"payments\" ON")
                .contains("AND \"payments\".\"paid_at\" >= CURRENT_DATE - INTERVAL '1 day'")
                .contains("WHERE (\"orders\".\"created\" >= CURRENT_DATE");
    }

    @Test
    void joinsWithoutColumnsSelectTheBaseTable() {
        JoinConfig join = new JoinConfig();
        join.setFromCollection("c");
        join.setLocalField("a");
        join.setForeignField("b");
        ReportSpec spec = new ReportSpec();
        spec.setJoins(List.of(join));

        assertThat(assembler.buildSelect("public", "o", spec, null, 1).sql()).startsWith("SELECT \"o\".* FROM");
    }
}
