package com.railcab.reports.dashboard.metric;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.query.Criteria;

import com.railcab.reports.constants.EnumHelper.FilterOperator;
import com.railcab.reports.constants.EnumHelper.FrequencyEnum;
import com.railcab.reports.dashboard.model.DashboardWidgetConfig;
import com.railcab.reports.dashboard.model.WidgetFilter;

class FilterCriteriaBuilderTest {

    private final FilterCriteriaBuilder builder = new FilterCriteriaBuilder();

    private static WidgetFilter filter(String field, FilterOperator operator, Object value) {
        WidgetFilter f = new WidgetFilter();
        f.setField(field);
        f.setOperator(operator);
        f.setValue(value);
        return f;
    }

    @Test
    void anEmptyWidgetMatchesEverything() {
        assertThat(builder.build(new DashboardWidgetConfig()).getCriteriaObject()).isEmpty();
    }

    @Test
    void tenantMerchantAndFiltersAreCombinedWithAnd() {
        DashboardWidgetConfig widget = new DashboardWidgetConfig();
        widget.setTenantId("t1");
        widget.setMerchantId("m1");
        widget.setFilters(List.of(filter("status", FilterOperator.EQ, "OK"),
                filter("channel", FilterOperator.IN, List.of("A", "B")), filter("type", FilterOperator.NE, "X")));

        Criteria criteria = builder.build(widget);

        String json = criteria.getCriteriaObject().toJson();
        assertThat(json).contains("$and").contains("t1").contains("m1").contains("OK").contains("$in")
                .contains("$ne");
    }

    @Test
    void unsupportedOperatorsAreRejected() {
        DashboardWidgetConfig widget = new DashboardWidgetConfig();
        widget.setFilters(List.of(filter("x", FilterOperator.GT, 1)));

        assertThatThrownBy(() -> builder.build(widget)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void frequenciesTranslateToInclusiveDateRanges() {
        LocalDate today = LocalDate.now();
        for (FrequencyEnum frequency : List.of(FrequencyEnum.TODAY, FrequencyEnum.YESTERDAY, FrequencyEnum.LAST_7_DAYS,
                FrequencyEnum.LAST_30_DAYS, FrequencyEnum.CURRENT_MONTH, FrequencyEnum.CURRENT_YEAR)) {
            DashboardWidgetConfig widget = new DashboardWidgetConfig();
            widget.setFrequency(frequency);
            widget.setDateField("createdDate");

            String json = builder.build(widget).getCriteriaObject().toJson();

            assertThat(json).contains("createdDate").contains("$gte").contains("$lte");
        }
        DashboardWidgetConfig yesterday = new DashboardWidgetConfig();
        yesterday.setFrequency(FrequencyEnum.YESTERDAY);
        yesterday.setDateField("d");
        assertThat(builder.build(yesterday).getCriteriaObject().toJson())
                .contains(today.minusDays(1).toString()).doesNotContain(today.toString());

        DashboardWidgetConfig custom = new DashboardWidgetConfig();
        custom.setFrequency(FrequencyEnum.CUSTOM);
        custom.setDateField("d");
        custom.setFromDate("2025-01-01");
        custom.setToDate("2025-01-31");
        assertThat(builder.build(custom).getCriteriaObject().toJson()).contains("2025-01-01").contains("2025-01-31");
    }

    @Test
    void frequencyFiltersNeedADateFieldAndASupportedFrequency() {
        DashboardWidgetConfig noField = new DashboardWidgetConfig();
        noField.setFrequency(FrequencyEnum.TODAY);
        assertThatThrownBy(() -> builder.build(noField)).isInstanceOf(IllegalArgumentException.class);
        noField.setDateField(" ");
        assertThatThrownBy(() -> builder.build(noField)).isInstanceOf(IllegalArgumentException.class);

        DashboardWidgetConfig unsupported = new DashboardWidgetConfig();
        unsupported.setFrequency(FrequencyEnum.LAST_24_HOURS);
        unsupported.setDateField("d");
        assertThatThrownBy(() -> builder.build(unsupported)).isInstanceOf(IllegalArgumentException.class);
    }
}
