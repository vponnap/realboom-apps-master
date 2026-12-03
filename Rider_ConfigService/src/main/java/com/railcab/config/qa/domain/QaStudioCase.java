package com.railcab.config.qa.domain;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A single-request API test case written in the portal. The Jenkins QA job turns every enabled case into a scenario.
 * Platform-wide data.
 *
 * @param id          generated UUID
 * @param number      the case number; {@link #tcId()} is built from it; assigned by the server, never reused
 * @param name        3 to 150 characters
 * @param description at most 500 characters, may be empty
 * @param module      area tag such as {@code uam}
 * @param subModule   at most 100 characters, may be empty
 * @param suite       REGRESSION or SMOKE
 * @param enabled     whether the Jenkins runner picks it up
 * @param auth        NONE, QA_ADMIN, CUSTOMER_A or CUSTOMER_B
 * @param method      GET, POST, PUT, PATCH or DELETE
 * @param path        starts with {@code /api/}
 * @param query       query parameters
 * @param headers     extra request headers
 * @param body        JSON text, or null
 * @param assertions  1 to 20 checks, one of them STATUS
 * @param version     optimistic lock; null until stored
 * @param createdBy   user id of the creator
 * @param createdAt   creation time
 * @param updatedBy   user id of the last editor
 * @param updatedAt   last change
 */
public record QaStudioCase(String id, int number, String name, String description, String module, String subModule, String suite,
                           boolean enabled, String auth, String method, String path, Map<String, String> query,
                           Map<String, String> headers, String body, List<QaStudioAssertion> assertions, Long version,
                           String createdBy, Instant createdAt, String updatedBy, Instant updatedAt) {

    /** The case number as shown, for example {@code ROU_ST_007}. */
    public String tcId() {
        return tcId(number);
    }

    public static String tcId(int number) {
        return String.format(Locale.ROOT, "%s%03d", QaConstants.STUDIO_TC_PREFIX, number);
    }

    /** The same case switched on or off. */
    public QaStudioCase withEnabled(boolean value, String user, Instant at) {
        return new QaStudioCase(id, number, name, description, module, subModule, suite, value, auth, method, path, query, headers, body,
                assertions, version, createdBy, createdAt, user, at);
    }

    /** The same case with a number assigned. */
    public QaStudioCase withNumber(int value) {
        return new QaStudioCase(id, value, name, description, module, subModule, suite, enabled, auth, method, path, query, headers, body,
                assertions, version, createdBy, createdAt, updatedBy, updatedAt);
    }
}
