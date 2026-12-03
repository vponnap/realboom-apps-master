package com.railcab.config.qa;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.railcab.config.qa.domain.QaRunCommand;
import com.railcab.config.qa.domain.QaRunCommand.ScenarioCommand;

/** Builders of valid QA uploads for the tests. */
final class QaTestData {

    static final Instant STARTED = Instant.parse("2026-10-20T08:00:00Z");

    private QaTestData() {
    }

    static ScenarioCommand scenario(String status) {
        return new ScenarioCommand("login.feature", "Login " + status, List.of("@A10", "@smoke"), "A10", status, 120L,
                "FAILED".equals(status) ? "boom" : null, null, null, null, null, null, null, null);
    }

    static QaRunCommand run(String env, String job, int build, ScenarioCommand... scenarios) {
        return new QaRunCommand(env, "@smoke", job, build, "https://jenkins.example/job/" + build, STARTED, 5000L, "doc-1", null, null, null, null, null, null, 
                new ArrayList<>(List.of(scenarios)));
    }

    static QaRunCommand valid() {
        return run("qa", "qa-e2e", 7, scenario("PASSED"), scenario("FAILED"), scenario("SKIPPED"));
    }

    /** The same upload as a JSON-ready map. */
    static Map<String, Object> validJson(String env, String job, int build, String... statuses) {
        List<Map<String, Object>> scenarios = new ArrayList<>();
        for (String s : statuses) {
            Map<String, Object> m = new java.util.LinkedHashMap<>();
            m.put("feature", "login.feature");
            m.put("name", "Login " + s);
            m.put("tags", List.of("@A10"));
            m.put("pilotId", "A10");
            m.put("status", s);
            m.put("durationMs", 120);
            m.put("failureMessage", "FAILED".equals(s) ? "boom" : null);
            scenarios.add(m);
        }
        Map<String, Object> doc = new java.util.LinkedHashMap<>();
        doc.put("environment", env);
        doc.put("tags", "@smoke");
        doc.put("jenkinsJob", job);
        doc.put("jenkinsBuildNumber", build);
        doc.put("jenkinsUrl", "https://jenkins.example/job/" + build);
        doc.put("startedAt", "2026-10-20T08:00:00Z");
        doc.put("durationMs", 5000);
        doc.put("documentId", "doc-1");
        doc.put("scenarios", scenarios);
        return doc;
    }
}
