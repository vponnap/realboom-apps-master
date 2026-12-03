package com.railcab.config.qa.domain;

import java.time.Instant;
import java.util.List;

/**
 * An upload as received, before validation; fields are boxed so that missing values can be reported.
 *
 * @param environment        target environment
 * @param tags               Cucumber tag filter
 * @param jenkinsJob         job name
 * @param jenkinsBuildNumber build number
 * @param jenkinsUrl         build link, optional
 * @param startedAt          run start
 * @param durationMs         run time
 * @param documentId         DMS id of the PDF, optional
 * @param release            release name, optional (derived by the server when blank)
 * @param suite              REGRESSION, SMOKE or OTHER, optional (derived from the tags)
 * @param workspace          UI or API, optional (API)
 * @param testSetId          test set that was run, optional
 * @param triggeredBy        who started it from the portal, optional
 * @param reportUrl          http(s) link to the Allure HTML report of the run, optional
 * @param scenarios          the scenarios
 */
public record QaRunCommand(String environment, String tags, String jenkinsJob, Integer jenkinsBuildNumber,
                           String jenkinsUrl, Instant startedAt, Long durationMs, String documentId, String release,
                           String suite, String workspace, String testSetId, String triggeredBy,
                           String reportUrl, List<ScenarioCommand> scenarios) {

    /**
     * One scenario of an upload as received.
     *
     * @param feature        feature name
     * @param name           scenario name
     * @param tags           tags
     * @param pilotId        pilot tag
     * @param status         PASSED, FAILED or SKIPPED
     * @param durationMs     run time
     * @param failureMessage failure text
     * @param tcId           test case number, optional
     * @param testKey        test case key, optional (derived by the server)
     * @param app            web app, optional
     * @param module         module, optional (derived from the tags)
     * @param subModule      sub-module, optional
     * @param endpoints      the API endpoints the scenario called, optional (at most 100)
     * @param evidence       the screenshots of the scenario, optional (at most 3)
     */
    public record ScenarioCommand(String feature, String name, List<String> tags, String pilotId, String status,
                                  Long durationMs, String failureMessage, String tcId, String testKey, String app,
                                  String module, String subModule, List<QaEndpointHit> endpoints,
                                  List<QaEvidence> evidence) {
    }
}
