package com.railcab.config.qa.domain;

import java.time.Instant;

/**
 * Index fields of one stored QA run (everything except the scenarios). Platform-wide: no tenant id.
 *
 * @param id                 generated UUID, stable across a replacing upload
 * @param environment        dev, qa, uat, local, pilot or live
 * @param tags               the Cucumber tag filter used
 * @param status             PASSED, FAILED or UNSTABLE, computed by the server
 * @param total              scenario count
 * @param passed             passed scenarios
 * @param failed             failed scenarios
 * @param skipped            skipped scenarios
 * @param durationMs         run time in milliseconds
 * @param startedAt          when the run started
 * @param jenkinsJob         Jenkins job name
 * @param jenkinsBuildNumber Jenkins build number
 * @param jenkinsUrl         link to the build, may be null
 * @param documentId         DMS id of the per-run PDF, may be null
 * @param createdAt          server time of the upload
 * @param release            release name such as QA_REG_OCT26_R2 ({@link QaConstants#LEGACY_RELEASE} for old runs)
 * @param suite              REGRESSION, SMOKE or OTHER
 * @param workspace          UI or API
 * @param testSetId          the test set this run executed, may be null
 * @param triggeredBy        who started the run from the portal, may be null
 * @param reportUrl          link to the generated Allure HTML report of this run, may be null
 */
public record QaRunSummary(String id, String environment, String tags, String status, int total, int passed,
                           int failed, int skipped, long durationMs, Instant startedAt, String jenkinsJob,
                           int jenkinsBuildNumber, String jenkinsUrl, String documentId, Instant createdAt,
                           String release, String suite, String workspace, String testSetId, String triggeredBy,
                           String reportUrl) {
}
