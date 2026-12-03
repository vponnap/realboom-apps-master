package com.railcab.config.qa.application;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import com.railcab.config.qa.domain.QaConstants;
import com.railcab.config.qa.domain.QaRunFilter;
import com.railcab.config.qa.domain.QaTestCaseFilter;
import com.railcab.config.qa.domain.QaValidationException;

/**
 * The common filters of the dashboard screens, checked and normalised (blank becomes null, the workspace defaults to UI,
 * dates become the start of the first day and the start of the day after the last).
 *
 * @param workspace   UI or API
 * @param environment environment
 * @param suite       REGRESSION, SMOKE or OTHER
 * @param release     release name
 * @param module      area
 * @param subModule   screen key or feature file name
 * @param status      PASSED, FAILED or SKIPPED
 * @param q           text to find
 * @param from        first instant included
 * @param to          first instant excluded
 */
public record QaDashboardQuery(String workspace, String environment, String suite, String release, String module,
                               String subModule, String status, String q, Instant from, Instant to) {

    /**
     * Builds a checked query.
     *
     * @param fromDate first day (ISO date), may be blank
     * @param toDate   last day included (ISO date), may be blank
     * @throws QaValidationException listing every wrong value
     */
    public static QaDashboardQuery of(String workspace, String environment, String suite, String release, String module,
                                      String subModule, String status, String q, String fromDate, String toDate) {
        List<String> problems = new ArrayList<>();
        String ws = blankToNull(workspace) == null ? QaConstants.WORKSPACE_UI : workspace.strip();
        if (!QaConstants.WORKSPACES.contains(ws)) {
            problems.add("workspace: must be UI or API");
        }
        String env = blankToNull(environment);
        if (env != null && !QaConstants.ENVIRONMENTS.contains(env)) {
            problems.add("environment: must be one of " + QaConstants.ENVIRONMENT_LIST);
        }
        String st = blankToNull(suite);
        if (st != null && !QaConstants.SUITES.contains(st)) {
            problems.add("suite: must be REGRESSION, SMOKE or OTHER");
        }
        String stat = blankToNull(status);
        if (stat != null && !QaConstants.SCENARIO_STATUSES.contains(stat)) {
            problems.add("status: must be PASSED, FAILED or SKIPPED");
        }
        String text = blankToNull(q);
        if (text != null && text.length() > QaConstants.MAX_QUERY_LENGTH) {
            problems.add("q: at most " + QaConstants.MAX_QUERY_LENGTH + " characters");
        }
        Instant from = day(fromDate, "from", 0, problems);
        Instant to = day(toDate, "to", 1, problems);
        if (!problems.isEmpty()) {
            throw new QaValidationException(problems);
        }
        return new QaDashboardQuery(ws, env, st, blankToNull(release), blankToNull(module), blankToNull(subModule), stat,
                text, from, to);
    }

    /** The run filter of this query (module, sub-module, status and text do not apply to runs). */
    public QaRunFilter toRunFilter() {
        return new QaRunFilter(environment, workspace, suite, release, from, to);
    }

    /** The test case filter of this query. */
    public QaTestCaseFilter toTestCaseFilter() {
        return new QaTestCaseFilter(workspace, environment, suite, module, subModule, status, text(), release, from, to);
    }

    private String text() {
        return q;
    }

    private static Instant day(String value, String field, int plusDays, List<String> problems) {
        String text = blankToNull(value);
        if (text == null) {
            return null;
        }
        try {
            return LocalDate.parse(text.strip()).plusDays(plusDays).atStartOfDay(ZoneOffset.UTC).toInstant();
        } catch (DateTimeException e) {
            problems.add(field + ": must be a date such as 2026-10-26");
            return null;
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
