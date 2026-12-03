package com.railcab.config.qa.domain;

import java.time.Instant;

/**
 * Which runs a query is about. Every field is optional (null = no restriction).
 *
 * @param environment dev, qa, uat, local, pilot or live
 * @param workspace   UI or API
 * @param suite       REGRESSION, SMOKE or OTHER
 * @param release     release name
 * @param from        runs that started at or after this instant
 * @param to          runs that started before this instant
 */
public record QaRunFilter(String environment, String workspace, String suite, String release, Instant from, Instant to) {

    /** No restriction at all. */
    public static QaRunFilter all() {
        return new QaRunFilter(null, null, null, null, null, null);
    }

    /** The same filter without the release restriction (for charts that compare releases). */
    public QaRunFilter withoutRelease() {
        return new QaRunFilter(environment, workspace, suite, null, from, to);
    }
}
