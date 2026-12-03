package com.railcab.reports.dashboard.metric;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Component;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.dashboard.model.DashboardWidgetConfig;
import com.railcab.reports.dashboard.model.WidgetFilter;

@Component
public class FilterCriteriaBuilder {

    public Criteria build(DashboardWidgetConfig widget) {

        List<Criteria> list = new ArrayList<>();

        // tenant & merchant
        if (widget.getTenantId() != null)
            list.add(Criteria.where(ReportsConstants.FIELD_TENANT_ID).is(widget.getTenantId()));

        if (widget.getMerchantId() != null)
            list.add(Criteria.where(ReportsConstants.FIELD_MERCHANT_ID).is(widget.getMerchantId()));

        // dynamic filters
        if (widget.getFilters() != null) {
            for (WidgetFilter f : widget.getFilters()) {
                switch (f.getOperator()) {
                    case EQ ->
                        list.add(Criteria.where(f.getField()).is(f.getValue()));
                    case IN ->
                        list.add(Criteria.where(f.getField()).in((List<?>) f.getValue()));
                    case NE ->
                        list.add(Criteria.where(f.getField()).ne(f.getValue()));
                    default ->
                        throw new IllegalArgumentException(
                            ReportsConstants.ERR_UNSUPPORTED_OPERATOR_PREFIX + f.getOperator());
                }
            }
        }

        // ✅ frequency filter (generic)
        if (widget.getFrequency() != null) {
            list.add(buildFrequencyCriteria(widget));
        }

        return list.isEmpty()
                ? new Criteria()
                : new Criteria().andOperator(list);
    }

    private Criteria buildFrequencyCriteria(DashboardWidgetConfig widget) {

        String field = widget.getDateField();
        if (field == null || field.isBlank()) {
            throw new IllegalArgumentException(ReportsConstants.ERR_DATE_FIELD_REQUIRED);
        }

        LocalDate today = LocalDate.now();
        LocalDate startDate;
        LocalDate endDate = today;

        switch (widget.getFrequency()) {
            case TODAY -> startDate = today;

            case YESTERDAY -> {
                startDate = today.minusDays(1);
                endDate = startDate;
            }

            case LAST_7_DAYS -> startDate = today.minusDays(6);
            case LAST_30_DAYS -> startDate = today.minusDays(29);
            case CURRENT_MONTH -> startDate = today.withDayOfMonth(1);
            case CURRENT_YEAR -> startDate = today.withDayOfYear(1);

            case CUSTOM -> {
                startDate = LocalDate.parse(widget.getFromDate());
                endDate   = LocalDate.parse(widget.getToDate());
            }

            default -> throw new IllegalArgumentException(
                    ReportsConstants.ERR_UNSUPPORTED_FREQUENCY_PREFIX + widget.getFrequency());
        }

        return Criteria.where(field)
                .gte(startDate.toString())   
                .lte(endDate.toString());    


    }

}
