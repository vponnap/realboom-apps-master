package com.railcab.config.qa.adapter.out;

/** Stored field names used in queries and scenario maps by the QA JPA and Mongo adapters. */
public final class QaPersistenceConstants {

    private QaPersistenceConstants() {
    }

    public static final String FIELD_STARTED_AT = "startedAt";
    public static final String FIELD_ID = "id";
    public static final String FIELD_UPDATED_AT = "updatedAt";
    public static final String FIELD_NAME = "name";
    public static final String FIELD_ENVIRONMENT = "environment";
    public static final String FIELD_JENKINS_JOB = "jenkinsJob";
    public static final String FIELD_JENKINS_BUILD_NUMBER = "jenkinsBuildNumber";
    public static final String FIELD_SCENARIOS = "scenarios";
    public static final String FIELD_MARKDOWN = "markdown";
    /** Mongo primary key field. */
    public static final String FIELD_MONGO_ID = "_id";

    // ---- runs (dashboard) ----
    public static final String FIELD_WORKSPACE = "workspace";
    public static final String FIELD_SUITE = "suite";
    public static final String FIELD_RELEASE = "release";
    public static final String FIELD_TEST_SET_ID = "testSetId";

    // ---- test cases ----
    public static final String FIELD_TEST_KEY = "testKey";
    public static final String FIELD_TC_ID = "tcId";
    public static final String FIELD_MODULE = "module";
    public static final String FIELD_SUB_MODULE = "subModule";
    public static final String FIELD_SUITES = "suites";
    public static final String FIELD_LATEST_STATUS = "latestStatus";
    public static final String FIELD_LAST_RUN_AT = "lastRunAt";
    public static final String FIELD_LAST_RELEASE = "lastRelease";

    // ---- endpoint inventory ----
    public static final String FIELD_PATH = "path";
    public static final String FIELD_METHOD = "method";
    public static final String FIELD_DOCUMENTED = "documented";
    public static final String FIELD_HIT_COUNT = "hitCount";
    public static final String FIELD_PRIVILEGE_NAME = "privilegeName";

    // ---- Test Case Studio ----
    public static final String FIELD_NUMBER = "number";
    public static final String FIELD_ENABLED = "enabled";
    public static final String FIELD_LAST_NUMBER = "lastNumber";
    public static final String ASSERTION_TYPE = "type";
    public static final String ASSERTION_PATH = "path";
    public static final String ASSERTION_NAME = "name";
    public static final String ASSERTION_EXPECTED = "expected";

    /** Escape character of the LIKE patterns built from a search text. */
    public static final char LIKE_ESCAPE = '\\';
    /** Separator of the suites stored in one column. */
    public static final String SUITE_SEPARATOR = ",";

    /** Keys of a stored scenario map. */
    public static final String SCENARIO_FEATURE = "feature";
    public static final String SCENARIO_NAME = "name";
    public static final String SCENARIO_TAGS = "tags";
    public static final String SCENARIO_PILOT_ID = "pilotId";
    public static final String SCENARIO_STATUS = "status";
    public static final String SCENARIO_DURATION_MS = "durationMs";
    public static final String SCENARIO_FAILURE_MESSAGE = "failureMessage";
    public static final String SCENARIO_TC_ID = "tcId";
    public static final String SCENARIO_TEST_KEY = "testKey";
    public static final String SCENARIO_APP = "app";
    public static final String SCENARIO_MODULE = "module";
    public static final String SCENARIO_SUB_MODULE = "subModule";
    public static final String SCENARIO_EVIDENCE = "evidence";
    public static final String EVIDENCE_DOCUMENT_ID = "documentId";
    public static final String EVIDENCE_KIND = "kind";
    public static final String EVIDENCE_NAME = "name";
    public static final String FIELD_CATEGORY = "category";

    /** Keys of a stored test case history entry. */
    public static final String HISTORY_RUN_ID = "runId";
    public static final String HISTORY_RELEASE = "release";
    public static final String HISTORY_STARTED_AT = "startedAt";
    public static final String HISTORY_STATUS = "status";
    public static final String HISTORY_DURATION_MS = "durationMs";
    public static final String HISTORY_FAILURE_MESSAGE = "failureMessage";
    public static final String HISTORY_REPORT_URL = "reportUrl";
    public static final String HISTORY_EVIDENCE = "evidence";

    /** Rows loaded with one SELECT before a bulk save, so saving them does not SELECT each row again before its UPDATE. */
    public static final int SAVE_PRELOAD_CHUNK = 500;
}
