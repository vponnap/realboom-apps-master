package com.railcab.config.qa.domain;

import java.time.Instant;

/**
 * Which test cases a query is about. Only the workspace is required; the others are null for "any".
 *
 * @param workspace   UI or API
 * @param environment environment
 * @param suite       the test case was seen in this suite
 * @param module      area
 * @param subModule   screen key or feature file name
 * @param status      latest status
 * @param q           text found in the name, test key or test case number (case-insensitive)
 * @param release     release of the newest run
 * @param from        newest run started at or after this instant
 * @param to          newest run started before this instant
 */
public record QaTestCaseFilter(String workspace, String environment, String suite, String module, String subModule,
                               String status, String q, String release, Instant from, Instant to) {

    /** Only a workspace. */
    public static QaTestCaseFilter of(String workspace) {
        return new QaTestCaseFilter(workspace, null, null, null, null, null, null, null, null, null);
    }

    /** The same filter with another status restriction. */
    public QaTestCaseFilter withStatus(String newStatus) {
        return new QaTestCaseFilter(workspace, environment, suite, module, subModule, newStatus, q, release, from, to);
    }
}
