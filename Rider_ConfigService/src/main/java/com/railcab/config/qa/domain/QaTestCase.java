package com.railcab.config.qa.domain;

import java.time.Instant;
import java.util.List;

/**
 * The aggregate of one test case in one workspace and environment: how it stands now and how often it ran. Built up
 * as runs are recorded ({@link QaTestCaseAggregator}). Platform-wide: no tenant id.
 *
 * @param id                 generated UUID
 * @param workspace          UI or API
 * @param environment        environment the runs were in
 * @param tcId               test case number such as ROU_RW_036, may be null
 * @param testKey            stable key of the test case
 * @param name               scenario name of the latest run
 * @param app                web app of a UI test, may be null
 * @param module             area
 * @param subModule          screen key or feature file name
 * @param suites             every suite the test case was seen in
 * @param latestStatus       status in the newest run
 * @param runCount           how many runs it was in (the "iteration")
 * @param passCount          runs it passed
 * @param failCount          runs it failed
 * @param skipCount          runs it was skipped
 * @param lastDurationMs     time it took in the newest run
 * @param lastRunAt          when the newest run started
 * @param lastRunId          the newest run
 * @param lastRelease        release of the newest run
 * @param lastReportUrl      Allure report link of the newest run, may be null
 * @param lastFailureMessage failure text of the newest run, null unless it failed
 * @param failureCategory    category of that failure, null unless it failed
 * @param firstSeenAt        when it first appeared
 * @param history            the newest results, newest first, at most 20
 */
public record QaTestCase(String id, String workspace, String environment, String tcId, String testKey, String name,
                         String app, String module, String subModule, List<String> suites, String latestStatus,
                         int runCount, int passCount, int failCount, int skipCount, long lastDurationMs,
                         Instant lastRunAt, String lastRunId, String lastRelease, String lastReportUrl, String lastFailureMessage,
                         String failureCategory, Instant firstSeenAt, List<QaTestCaseResult> history) {
}
