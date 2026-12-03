package com.railcab.reports.htmltemplate.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.railcab.reports.constants.EnumHelper.ReportFrequencyEnum;
import com.railcab.reports.htmltemplate.domain.CustomFieldCatalog;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateLimitException;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.reportsconfig.model.SearchFilterRequest;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;

class HtmlReportModelBuilderTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-10-25T18:45:00Z"), ZoneOffset.UTC);

    private final CustomFieldCatalog catalog = product -> "RIDES".equals(product)
            ? List.of(new CustomFieldCatalog.CustomField("driverRating", "Driver rating", "DECIMAL", false),
                    new CustomFieldCatalog.CustomField("pan", "PAN", "STRING", true),
                    new CustomFieldCatalog.CustomField("vehicle", "Vehicle", "STRING", false))
            : List.of();

    private final HtmlReportModelBuilder builder = new HtmlReportModelBuilder(CLOCK, catalog, "Asia/Kolkata");

    private static TemplateConfig template() {
        TemplateConfig template = new TemplateConfig();
        template.setProductName("RIDES");
        template.setTemplateName("Ride summary");
        return template;
    }

    private static ReportSpec spec() {
        ReportSpec spec = new ReportSpec();
        spec.setReportCode("RIDES_DAILY_1");
        spec.setOutputFileName("Daily rides");
        spec.setReportFrequency(ReportFrequencyEnum.DAILY);
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("bookingId", "Booking");
        headers.put("rider_name", "Rider");
        headers.put("amount", "Amount");
        spec.setCustomizedHeaderColumns(headers);
        spec.setAmountFieldName("amount");
        spec.setSensitiveColumns(List.of("vehicle"));
        SearchFilterRequest filter = new SearchFilterRequest();
        filter.setFieldName("status");
        filter.setOperator("EQ");
        filter.setFieldValue("COMPLETED");
        spec.setFilters(List.of(filter));
        spec.setManualFromDate(LocalDate.of(2026, 10, 1));
        spec.setManualToDate(LocalDate.of(2026, 10, 7));
        return spec;
    }

    private static Map<String, Object> ride(String id, String rider, Object amount) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("bookingId", id);
        row.put("rider", Map.of("name", rider));
        row.put("amount", amount);
        row.put("driverRating", 4.5);
        row.put("pan", "ABCDE1234F");
        row.put("vehicle", "KA01AB1234");
        row.put("internal", "not a column");
        return row;
    }

    @Test
    @SuppressWarnings("unchecked")
    void buildsTheReportModelLikeTheCodeBuiltPdf() {
        Map<String, Object> model = builder.forReport(template(), spec(),
                List.of(ride("B1", "Asha", new BigDecimal("10.50")), ride("B2", "राहुल", 5)).iterator(), 10);

        assertThat(model).containsEntry("reportName", "Daily rides").containsEntry("reportCode", "RIDES_DAILY_1")
                .containsEntry("applicationName", "RIDES").containsEntry("productName", "RIDES")
                .containsEntry("templateName", "Ride summary").containsEntry("frequency", "DAILY")
                .containsEntry("fromDate", "01-10-2026").containsEntry("toDate", "07-10-2026")
                .containsEntry("timeZone", "Asia/Kolkata").containsEntry("generatedAt", "26-10-2026 00:15")
                .containsEntry("generatedDate", "26-10-2026").containsEntry("rowCount", 2)
                .containsEntry("totalCount", 2).containsEntry("totalAmount", "15.50")
                .containsEntry("hasTotalAmount", true).containsEntry("hasRows", true)
                .containsEntry("columnCount", 3).containsEntry("hasParameters", true)
                .containsEntry("hasCustomFields", true);
        List<Map<String, Object>> columns = (List<Map<String, Object>>) model.get("columns");
        assertThat(columns).extracting(c -> c.get("label")).containsExactly("Booking", "Rider", "Amount");
        assertThat(columns.get(2)).containsEntry("key", "amount").containsEntry("number", 3);
        assertThat((List<Map<String, Object>>) model.get("parameters")).containsExactly(
                Map.of("name", "status", "operator", "EQ", "value", "COMPLETED"));

        List<Map<String, Object>> rows = (List<Map<String, Object>>) model.get("rows");
        assertThat(rows.get(0)).containsEntry("number", 1).containsEntry("odd", true).containsEntry("even", false);
        assertThat((List<String>) rows.get(0).get("cells")).containsExactly("B1", "Asha", "10.50");
        assertThat((List<String>) rows.get(1).get("cells")).containsExactly("B2", "राहुल", "5");
        Map<String, Object> fields = (Map<String, Object>) rows.get(0).get("fields");
        assertThat(fields).containsEntry("rider_name", "Asha").containsEntry("driverRating", "4.5")
                .doesNotContainKeys("pan", "vehicle", "internal");
        assertThat((List<Map<String, Object>>) model.get("customFields")).extracting(f -> f.get("name"))
                .containsExactly("driverRating", "pan", "vehicle");
    }

    @Test
    void plainHeaderColumnsAndNoAmountWork() {
        ReportSpec spec = new ReportSpec();
        spec.setHeaderColumns(List.of("bookingId"));
        spec.setReportCode("CODE");

        Map<String, Object> model = builder.forReport(new TemplateConfig(), spec, null, 10);

        assertThat(model).containsEntry("reportName", "CODE").containsEntry("totalAmount", "")
                .containsEntry("hasTotalAmount", false).containsEntry("hasRows", false)
                .containsEntry("fromDate", "").containsEntry("frequency", "").containsEntry("hasParameters", false);
    }

    @Test
    void failsClearlyWhenTheReportHasMoreRowsThanAllowed() {
        List<Map<String, Object>> rows = List.of(ride("1", "a", 1), ride("2", "b", 1), ride("3", "c", 1));

        assertThatThrownBy(() -> builder.forReport(template(), spec(), rows.iterator(), 2))
                .isInstanceOf(HtmlTemplateLimitException.class)
                .hasMessageContaining("more than 2 rows")
                .satisfies(ex -> assertThat(((HtmlTemplateLimitException) ex).getLimit())
                        .isEqualTo(HtmlTemplateLimitException.Limit.ROWS));
        assertThat(builder.forReport(template(), spec(), rows.subList(0, 2).iterator(), 2)).containsEntry("rowCount", 2);
    }

    @Test
    void timeZoneComesFromTemplateThenReportThenDefault() {
        TemplateConfig template = template();
        ReportSpec spec = spec();
        spec.setBusinessTimeZone("Asia/Dubai");
        assertThat(builder.forReport(template, spec, null, 1)).containsEntry("timeZone", "Asia/Dubai")
                .containsEntry("generatedAt", "25-10-2026 22:45");
        template.setRenderTimeZone("Europe/London");
        assertThat(builder.forReport(template, spec, null, 1)).containsEntry("timeZone", "Europe/London");
        template.setRenderTimeZone("Not/AZone");
        spec.setBusinessTimeZone(" ");
        assertThat(builder.forReport(template, spec, null, 1)).containsEntry("timeZone", "Asia/Kolkata");
        HtmlReportModelBuilder badDefault = new HtmlReportModelBuilder(CLOCK, catalog, "nonsense");
        assertThat(badDefault.zone((String) null).getId()).isEqualTo("UTC");
    }

    @Test
    @SuppressWarnings("unchecked")
    void previewUsesBuiltInSampleOrTheGivenData() {
        Map<String, Object> builtIn = builder.forPreview(null, null, null, null, 200);
        assertThat(builtIn).containsEntry("reportName", "Daily ride summary (sample)").containsEntry("rowCount", 8)
                .containsEntry("hasTotalAmount", true);
        assertThat(builder.fieldKeysOf(null, null)).contains("bookingId", "amount", "driverRating");

        HtmlSampleData sample = new HtmlSampleData("Mine", null, null, null,
                java.util.Arrays.asList(new HtmlSampleData.Column("x", null), null), List.of(Map.of("x", "1")),
                java.util.Arrays.asList(new HtmlSampleData.Parameter("p", "=", "v"), null), null, null);
        Map<String, Object> model = builder.forPreview(sample, "RIDES", "T", "Asia/Tokyo", 200);
        assertThat(model).containsEntry("reportName", "Mine").containsEntry("templateName", "T")
                .containsEntry("timeZone", "Asia/Tokyo").containsEntry("hasTotalAmount", false);
        assertThat((List<Map<String, Object>>) model.get("columns")).singleElement()
                .satisfies(c -> assertThat(c).containsEntry("label", "x"));
        assertThat((List<Map<String, Object>>) model.get("customFields")).hasSize(3);
        assertThat(builder.fieldKeysOf(sample, "RIDES")).containsExactly("x", "driverRating", "pan", "vehicle");
    }
}
