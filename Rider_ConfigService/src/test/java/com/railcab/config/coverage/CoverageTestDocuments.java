package com.railcab.config.coverage;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Builds collector documents (schemaVersion 1) as plain maps for the coverage tests. */
final class CoverageTestDocuments {

    private CoverageTestDocuments() {
    }

    static Map<String, Object> figure(double pct) {
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("covered", 50);
        f.put("total", 100);
        f.put("pct", pct);
        return f;
    }

    /** An ok project with the given lines and branches percentages. */
    static Map<String, Object> project(String key, double lines, double branches) {
        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("lines", figure(lines));
        metrics.put("branches", figure(branches));
        metrics.put("statements", null);
        metrics.put("methods", figure(80));
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("key", key);
        p.put("kind", "backend");
        p.put("status", "ok");
        p.put("measuredAt", "2026-10-20T10:00:00Z");
        p.put("metrics", metrics);
        Map<String, Object> group = new LinkedHashMap<>();
        group.put("name", "com.example.pkg");
        group.put("lines", figure(lines));
        p.put("groups", new ArrayList<>(List.of(group)));
        return p;
    }

    static Map<String, Object> missing(String key) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("key", key);
        p.put("kind", "web");
        p.put("status", "missing");
        p.put("measuredAt", null);
        p.put("metrics", null);
        p.put("groups", new ArrayList<>());
        return p;
    }

    @SafeVarargs
    static Map<String, Object> document(Map<String, Object>... projects) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("schemaVersion", 1);
        d.put("generatedAt", "2026-10-20T10:00:00Z");
        Map<String, Object> source = new LinkedHashMap<>();
        source.put("gitBranch", "dev");
        source.put("gitCommit", "abc1234");
        d.put("source", source);
        Map<String, Object> thresholds = new LinkedHashMap<>();
        thresholds.put("floor", 70);
        thresholds.put("target", 90);
        d.put("thresholds", thresholds);
        d.put("projects", new ArrayList<>(List.of(projects)));
        return d;
    }

    static Map<String, Object> valid() {
        return document(project("Rider_UAM", 91, 92), missing("Rider_Web"));
    }

    @SuppressWarnings("unchecked")
    static List<Map<String, Object>> projects(Map<String, Object> document) {
        return (List<Map<String, Object>>) document.get("projects");
    }
}
