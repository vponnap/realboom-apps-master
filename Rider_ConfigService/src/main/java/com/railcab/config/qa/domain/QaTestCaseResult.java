package com.railcab.config.qa.domain;

import java.time.Instant;

/**
 * One result of a test case in one run (the test case keeps the newest 20).
 *
 * @param runId          the run
 * @param release        the run's release
 * @param startedAt      when the run started
 * @param status         PASSED, FAILED or SKIPPED
 * @param durationMs     time the test case took in that run
 * @param failureMessage masked failure text, null unless it failed
 * @param reportUrl      Allure report link of that run, may be null
 * @param evidence       the screenshots of that scenario, empty when there are none
 */
public record QaTestCaseResult(String runId, String release, Instant startedAt, String status, long durationMs,
                               String failureMessage, String reportUrl,
                               java.util.List<QaEvidence> evidence) {

    public QaTestCaseResult {
        evidence = evidence == null ? java.util.List.of() : java.util.List.copyOf(evidence);
    }
}
