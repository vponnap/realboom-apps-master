package com.railcab.reports.dashboard.metric;

import java.util.List;
import java.util.Map;

import com.railcab.reports.constants.EnumHelper.ChartType;

public interface ChartBuilder {

    ChartType getChartType();

    Map<String, Object> build(List<Map<String, Object>> raw);
}
