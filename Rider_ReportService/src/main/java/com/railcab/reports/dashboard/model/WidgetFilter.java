package com.railcab.reports.dashboard.model;

import com.railcab.reports.constants.EnumHelper.FilterOperator;

import lombok.Data;

@Data
public class WidgetFilter {

    private String field;
    private FilterOperator operator;
    private Object value;
}
