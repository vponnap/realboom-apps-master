package com.railcab.config.qa.domain;

/**
 * What Jenkins is asked to run.
 *
 * @param workspace     UI or API (chooses the job)
 * @param environment   a trigger environment (never live or production)
 * @param suite         REGRESSION, SMOKE or OTHER
 * @param tagExpression validated Cucumber tag expression
 * @param release       release name the run will be published under
 * @param testSetId     test set being run, may be null
 * @param triggeredBy   user id who started it
 */
public record QaBuildRequest(String workspace, String environment, String suite, String tagExpression, String release,
                             String testSetId, String triggeredBy) {
}
