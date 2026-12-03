package com.railcab.reports.dashboard.metric;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.railcab.reports.constants.EnumHelper.ChartType;

@Component
public class PieChartBuilder implements ChartBuilder {

    @Override
    public ChartType getChartType() {
        return ChartType.PIE;
    }

    @Override
    public Map<String, Object> build(List<Map<String, Object>> raw) {

        List<String> labels = raw.stream()
                .map(r -> r.get("label").toString())
                .collect(Collectors.toList());

        List<Long> values = raw.stream()
                .map(r -> ((Number) r.get("value")).longValue())
                .collect(Collectors.toList());

        return Map.of(
                "labels", labels,
                "data", values
        );
    }
}
