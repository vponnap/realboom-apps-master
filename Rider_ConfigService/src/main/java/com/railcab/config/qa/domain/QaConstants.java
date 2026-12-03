package com.railcab.config.qa.domain;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/** Fixed values of the QA automation feature: limits, closed value sets and messages. */
public final class QaConstants {

    private QaConstants() {
    }

    /** Largest accepted run body, in bytes (about 2 MB). */
    public static final int MAX_RUN_BODY_BYTES = 2 * 1024 * 1024;
    /** Largest accepted markdown, in bytes (512 KB). */
    public static final int MAX_MARKDOWN_BYTES = 512 * 1024;
    /** Largest accepted document request body: the markdown plus room for name, title and JSON escaping. */
    public static final int MAX_DOCUMENT_BODY_BYTES = 4 * MAX_MARKDOWN_BYTES;
    public static final int MAX_SCENARIOS = 5000;
    public static final int MAX_FAILURE_MESSAGE = 2000;
    public static final int MAX_ERRORS = 20;

    public static final int MAX_TAGS_LENGTH = 500;
    public static final int MAX_JOB_LENGTH = 200;
    public static final int MAX_URL_LENGTH = 500;
    public static final int MAX_DOCUMENT_ID_LENGTH = 100;
    public static final int MAX_FEATURE_LENGTH = 300;
    public static final int MAX_SCENARIO_NAME_LENGTH = 500;
    public static final int MAX_SCENARIO_TAGS = 50;
    public static final int MAX_SCENARIO_TAG_LENGTH = 100;
    public static final int MAX_PILOT_ID_LENGTH = 50;
    public static final int MAX_TITLE_LENGTH = 200;

    /** Page size cap of the run list. */
    public static final int MAX_PAGE_SIZE = 50;
    public static final int DEFAULT_PAGE_SIZE = 20;
    /** Most documents the list returns. */
    public static final int MAX_DOCUMENTS = 200;

    public static final Set<String> ENVIRONMENTS = Set.of("dev", "qa", "uat", "local", "pilot", "live");
    /** The environments in a stable order for messages. */
    public static final String ENVIRONMENT_LIST = String.join(", ", new TreeSet<>(ENVIRONMENTS));
    public static final String STATUS_PASSED = "PASSED";
    public static final String STATUS_FAILED = "FAILED";
    public static final String STATUS_UNSTABLE = "UNSTABLE";
    public static final String STATUS_SKIPPED = "SKIPPED";
    public static final Set<String> SCENARIO_STATUSES = Set.of(STATUS_PASSED, STATUS_FAILED, STATUS_SKIPPED);

    // ---- dashboard: workspaces, suites, failure categories, limits ----
    public static final String WORKSPACE_UI = "UI";
    public static final String WORKSPACE_API = "API";
    /** Default for an upload that does not say (the API suite was the only one before the workspaces existed). */
    public static final String DEFAULT_WORKSPACE = WORKSPACE_API;
    public static final Set<String> WORKSPACES = Set.of(WORKSPACE_UI, WORKSPACE_API);

    public static final String SUITE_REGRESSION = "REGRESSION";
    public static final String SUITE_SMOKE = "SMOKE";
    public static final String SUITE_OTHER = "OTHER";
    public static final Set<String> SUITES = Set.of(SUITE_REGRESSION, SUITE_SMOKE, SUITE_OTHER);
    /** The suites in display order. */
    public static final List<String> SUITE_ORDER = List.of(SUITE_REGRESSION, SUITE_SMOKE, SUITE_OTHER);
    public static final String TAG_REGRESSION = "@regression";
    public static final String TAG_SMOKE = "@smoke";
    public static final String TAG_SCREEN_PREFIX = "@screen-";

    /** Release stored for runs uploaded before releases existed. */
    public static final String LEGACY_RELEASE = "LEGACY";
    public static final Pattern RELEASE = Pattern.compile("^[A-Z0-9_]{1,64}$");
    /** Test case number, for example ROU_RW_036 (ROU = RealBoom). */
    public static final Pattern TC_ID = Pattern.compile("^ROU_[A-Z]+_\\d{3,}$");
    public static final String DEFAULT_MODULE = "general";
    public static final int MAX_TEST_KEY_LENGTH = 300;
    public static final int MAX_APP_LENGTH = 40;
    public static final int MAX_MODULE_LENGTH = 40;
    public static final int MAX_SUB_MODULE_LENGTH = 120;
    public static final int MAX_TEST_SET_ID_LENGTH = 36;
    public static final int MAX_TRIGGERED_BY_LENGTH = 100;
    /** Area tags that make a module; a scenario with none is in {@link #DEFAULT_MODULE}. */
    public static final Set<String> MODULE_TAGS = Set.of("uam", "matrimony", "platform", "wallet", "payment",
            "customer-service", "ride", "dispatch", "pricing", "config", "audit", "workflow", "admin", "reports",
            "onboarding", "location", "train", "driver-earnings", "nms", "nms-safety", "search", "dms");

    public static final String CATEGORY_ASSERTION = "ASSERTION";
    public static final String CATEGORY_TIMEOUT = "TIMEOUT";
    public static final String CATEGORY_ELEMENT_NOT_FOUND = "ELEMENT_NOT_FOUND";
    public static final String CATEGORY_ENVIRONMENT = "ENVIRONMENT";
    public static final String CATEGORY_SCRIPT_ERROR = "SCRIPT_ERROR";
    public static final String CATEGORY_OTHER = "OTHER";

    /** Runs looked at for the overview, trend and release charts (newest first). */
    public static final int MAX_OVERVIEW_RUNS = 500;
    public static final int MAX_RELEASES_IN_CHART = 12;
    public static final int MAX_TREND_DAYS = 90;
    public static final int MAX_FILTER_RELEASES = 50;
    /** Most test cases read for one analysis (failures, facets, executive summary). */
    public static final int MAX_ANALYSIS_ROWS = 5000;
    public static final int MAX_EXPORT_ROWS = 5000;
    public static final int MAX_LIST_ITEMS = 20;
    public static final int MAX_RISKS = 10;
    public static final int MAX_SLOWEST = 5;
    public static final int MAX_HISTORY = 20;
    public static final int MAX_QUERY_LENGTH = 100;
    public static final int MAX_TEST_SETS = 200;

    // ---- test sets and the Jenkins trigger ----
    public static final int MIN_TEST_SET_NAME = 3;
    public static final int MAX_TEST_SET_NAME = 100;
    public static final int MAX_TEST_SET_DESCRIPTION = 500;
    public static final int MAX_TAG_EXPRESSION = 300;
    /** Environments a run may be started in from the portal: never live, never production. */
    public static final Set<String> TRIGGER_ENVIRONMENTS = Set.of("dev", "qa", "uat", "local", "pilot");
    public static final String TRIGGER_ENVIRONMENT_LIST = String.join(", ", new TreeSet<>(TRIGGER_ENVIRONMENTS));

    public static final String MESSAGE_TEST_CASE_NOT_FOUND = "QA test case not found";
    public static final String MESSAGE_TEST_SET_NOT_FOUND = "QA test set not found";
    public static final String MESSAGE_TEST_SET_NAME_TAKEN = "A QA test set with this name already exists";
    public static final String MESSAGE_TEST_SET_CHANGED =
            "The QA test set was changed by someone else; reload it and try again";
    public static final String MESSAGE_TRIGGER_DISABLED = "Starting QA runs from the portal is not switched on";

    // ---- API endpoint inventory ----
    public static final String UNDOCUMENTED_MODULE = "undocumented";
    public static final String UNKNOWN_SUB_MODULE = "unknown";
    public static final String MESSAGE_ENDPOINT_NOT_FOUND = "QA endpoint not found";
    public static final int MAX_MAPPED_TEST_KEYS = 50;
    public static final int MAX_ENDPOINTS_PER_SCENARIO = 100;
    public static final int MAX_ENDPOINT_PATH = 300;
    public static final int MAX_ENDPOINT_CALLS = 1_000_000;
    public static final int MAX_ENDPOINT_STATUSES = 20;
    public static final int MAX_SYNC_ENTRIES = 5000;
    public static final int MAX_ENDPOINT_ROWS = 10_000;
    /**
     * A catalog entry ending in {@code **} only counts as a match for a call when it names at least this many fixed segments before the
     * wildcard ({@code /api/v1/uam/**} has 3). The real catalog holds legacy entries such as {@code GET /api/v1/**}, which would otherwise
     * claim every call that has no entry of its own and hide the undocumented endpoints.
     */
    public static final int MIN_FIXED_SEGMENTS_BEFORE_REST = 3;
    public static final int MAX_SYNC_SOURCE = 100;
    public static final int MAX_CATALOG_NAME = 120;
    public static final int MAX_CATALOG_TEXT = 500;
    public static final int MAX_CATALOG_MODULE = 60;
    public static final Set<String> HTTP_METHODS = Set.of("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "OPTIONS");
    /** The HTTP methods in display order. */
    public static final List<String> METHOD_ORDER = List.of("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "OPTIONS");
    public static final Set<String> OPERATIONS = Set.of("CREATE", "READ", "LIST", "UPDATE", "DELETE", "MANAGE");

    // ---- Test Case Studio ----
    public static final String STUDIO_TC_PREFIX = "ROU_ST_";
    public static final int MIN_STUDIO_NAME = 3;
    public static final int MAX_STUDIO_NAME = 150;
    public static final int MAX_STUDIO_DESCRIPTION = 500;
    public static final int MAX_STUDIO_SUB_MODULE = 100;
    public static final int MAX_STUDIO_PATH = 300;
    public static final int MAX_STUDIO_QUERY = 20;
    public static final int MAX_STUDIO_HEADERS = 10;
    public static final int MAX_STUDIO_VALUE = 500;
    public static final int MAX_STUDIO_NAME_PART = 64;
    public static final int MAX_STUDIO_BODY_BYTES = 16 * 1024;
    public static final int MAX_STUDIO_ASSERTIONS = 20;
    public static final int MAX_STUDIO_JSON_PATH = 200;
    public static final int MAX_STUDIO_STATUS_CODES = 5;
    public static final int MAX_STUDIO_TIME_MS = 60_000;
    public static final int MAX_STUDIO_EXPORT = 2000;
    public static final int MAX_STUDIO_REQUEST_BYTES = 128 * 1024;
    public static final String STUDIO_COUNTER_ID = "studio";
    public static final String STUDIO_PATH_PREFIX = "/api/";
    public static final Set<String> STUDIO_SUITES = Set.of(SUITE_REGRESSION, SUITE_SMOKE);
    public static final Set<String> STUDIO_AUTH = Set.of("NONE", "QA_ADMIN", "CUSTOMER_A", "CUSTOMER_B");
    public static final Set<String> STUDIO_METHODS = Set.of("GET", "POST", "PUT", "PATCH", "DELETE");
    public static final Set<String> STUDIO_BODY_METHODS = Set.of("POST", "PUT", "PATCH");
    public static final Set<String> STUDIO_ASSERTION_TYPES = Set.of("STATUS", "JSON_PATH_EXISTS", "JSON_PATH_EQUALS",
            "JSON_PATH_CONTAINS", "HEADER_CONTAINS", "MAX_TIME_MS");
    /** Request headers a studio case may never set: identity, routing and framing belong to the runner. */
    public static final Set<String> STUDIO_FORBIDDEN_HEADERS = Set.of("authorization", "proxy-authorization", "cookie", "set-cookie",
            "host", "content-length", "x-rider-service-token");
    public static final String STUDIO_FORBIDDEN_HEADER_PREFIX = "x-forwarded-";
    /** Area tag shape: the module of a studio case. */
    public static final Pattern STUDIO_MODULE = Pattern.compile("^[a-z][a-z0-9-]{1,39}$");
    public static final Pattern STUDIO_NAME_PART = Pattern.compile("^[A-Za-z0-9_.\\[\\]-]{1,64}$");
    public static final Pattern STUDIO_HEADER_NAME = Pattern.compile("^[A-Za-z0-9-]{1,64}$");
    public static final String MESSAGE_STUDIO_NOT_FOUND = "QA studio case not found";
    public static final String MESSAGE_STUDIO_CHANGED = "The QA studio case was changed by someone else; reload it and try again";

    // ---- API documents and evidence ----
    public static final String CATEGORY_QA = "QA";
    public static final String CATEGORY_API = "API";
    public static final Set<String> DOCUMENT_CATEGORIES = Set.of(CATEGORY_QA, CATEGORY_API);
    public static final String API_DOCUMENT_PREFIX = "api-";
    public static final int MAX_DOCUMENT_MODULE = 60;
    public static final Pattern DOCUMENT_MODULE = Pattern.compile("^[a-z][a-z0-9-]*$");
    public static final int MAX_EVIDENCE_PER_SCENARIO = 3;
    public static final int MAX_EVIDENCE_PER_RUN = 600;
    public static final int MAX_EVIDENCE_NAME = 100;
    public static final Set<String> EVIDENCE_KINDS = Set.of("SCREEN", "FAILURE");
    public static final Pattern EVIDENCE_DOCUMENT_ID = Pattern.compile("^[A-Za-z0-9-]{1,100}$");

    public static final Pattern DOCUMENT_NAME = Pattern.compile("^[a-z0-9-]{1,64}$");

    public static final String MESSAGE_RUN_NOT_FOUND = "QA run not found";
    public static final String MESSAGE_DOCUMENT_NOT_FOUND = "QA document not found";
    public static final String MESSAGE_INVALID = "QA request is invalid";
    public static final String DEFAULT_FIELD = "body";
}
