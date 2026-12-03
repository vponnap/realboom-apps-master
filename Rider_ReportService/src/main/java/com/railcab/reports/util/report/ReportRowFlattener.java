package com.railcab.reports.util.report;

import java.util.LinkedHashMap;
import java.util.Map;

public final class ReportRowFlattener {

    private ReportRowFlattener() {
    }

    public static Map<String, Object> flattenRow(Map<String, Object> source, String separator) {
        Map<String, Object> target = new LinkedHashMap<>();
        flatten("", source, target, separator);
        return target;
    }

    @SuppressWarnings("unchecked")
    private static void flatten(String prefix, Map<String, Object> source, Map<String, Object> target, String separator) {
        for (Map.Entry<String, Object> entry : source.entrySet()) {
            String key = prefix.isEmpty() ? entry.getKey() : prefix + separator + entry.getKey();

            Object value = entry.getValue();

            if (value instanceof Map<?, ?> map) {
                flatten(key, (Map<String, Object>) map, target, separator);
            } else {
                // do not overwrite already existing flat fields
                target.putIfAbsent(key, value);
            }
        }
    }
}

