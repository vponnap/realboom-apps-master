package com.railcab.reports.dashboard.service;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import jakarta.annotation.PostConstruct;

import org.springframework.stereotype.Service;

import com.railcab.reports.dashboard.metric.ChartBuilder;
import com.railcab.reports.dashboard.metric.GenericAggregationMetricProvider;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.dashboard.model.DashboardWidgetConfig;

import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class DashboardService {

    private final GenericAggregationMetricProvider metricProvider;

    private final List<ChartBuilder> chartBuilders;

    public DashboardService(GenericAggregationMetricProvider metricProvider, List<ChartBuilder> chartBuilders) {
        this.metricProvider = metricProvider;
        this.chartBuilders = chartBuilders;
    }

    @PostConstruct
    public void logBuilders() {
        if (chartBuilders == null || chartBuilders.isEmpty()) {
            log.warn(ReportsConstants.LOG_DASHBOARD_NO_BUILDERS);
        } else {
            chartBuilders.forEach(b ->
                log.info(ReportsConstants.LOG_DASHBOARD_BUILDER_LOADED, b.getChartType()));
        }
    }

    public Map<String, Object> render(DashboardWidgetConfig widget) {

        if (widget == null) {
            throw new IllegalArgumentException(ReportsConstants.ERR_WIDGET_CONFIG_NULL);
        }

        log.info(ReportsConstants.LOG_DASHBOARD_RENDERING,
                widget.getWidgetId(),
                widget.getWidgetName(),
                widget.getChartType());

        log.debug(ReportsConstants.LOG_DASHBOARD_WIDGET_FULL, widget);

        if (widget.getChartType() == null) {
            throw new IllegalArgumentException(ReportsConstants.ERR_WIDGET_CHART_TYPE_REQUIRED);
        }

        // 1️⃣ Get raw aggregated data
        List<Map<String, Object>> raw = metricProvider.compute(widget);

        log.info(ReportsConstants.LOG_DASHBOARD_RAW_SIZE, raw.size());
        log.debug(ReportsConstants.LOG_DASHBOARD_RAW_DATA, raw);

        // 2️⃣ Find matching builder
        ChartBuilder builder = chartBuilders.stream()
            .filter(b -> b.getChartType().equals(widget.getChartType()))
            .findFirst()
            .orElseThrow(() -> {
                String supported = chartBuilders.stream()
                        .map(b -> b.getChartType().name())
                        .collect(Collectors.joining(", "));
                return new IllegalArgumentException(
                    ReportsConstants.ERR_UNSUPPORTED_CHART_TYPE_PREFIX + widget.getChartType()
                    + ReportsConstants.ERR_SUPPORTED_TYPES_PREFIX + supported + ReportsConstants.ERR_SUPPORTED_TYPES_SUFFIX);
            });

        log.info(ReportsConstants.LOG_DASHBOARD_USING_BUILDER, builder.getClass().getSimpleName());

        // 3️⃣ Build chart response
        Map<String, Object> result = builder.build(raw);

        log.info(ReportsConstants.LOG_DASHBOARD_BUILD_DONE, widget.getWidgetId());
        log.debug(ReportsConstants.LOG_DASHBOARD_FINAL_RESPONSE, result);

        return result;
    }
}
