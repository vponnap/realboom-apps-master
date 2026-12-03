package com.railcab.config.coverage.domain;

import java.util.Set;
import java.util.regex.Pattern;

/** Fixed values of the code-coverage feature: schema version, validation limits and the closed value sets. */
public final class CoverageConstants {

    /** The only collector document version this service accepts. */
    public static final int SCHEMA_VERSION = 1;
    /** Largest accepted request body, in bytes (about 2 MB). */
    public static final int MAX_BODY_BYTES = 2 * 1024 * 1024;
    public static final int MIN_PROJECTS = 1;
    public static final int MAX_PROJECTS = 100;
    public static final int MAX_GROUPS_PER_PROJECT = 60;
    public static final int MAX_KEY_LENGTH = 80;
    public static final int MAX_GROUP_NAME_LENGTH = 200;
    public static final int MAX_GIT_VALUE_LENGTH = 200;
    /** Validation stops collecting messages after this many, so a hostile document cannot build a huge error body. */
    public static final int MAX_ERRORS = 20;

    /** Page size cap of the list endpoint. */
    public static final int MAX_PAGE_SIZE = 50;
    public static final int DEFAULT_PAGE_SIZE = 20;
    /** Most run ids examined for deletion by one retention pass (bounds the work; the next upload continues). */
    public static final int RETENTION_BATCH = 500;

    public static final Pattern PROJECT_KEY = Pattern.compile("^[A-Za-z0-9_.-]{1," + MAX_KEY_LENGTH + "}$");
    public static final Set<String> KINDS = Set.of("backend", "web");
    public static final String STATUS_OK = "ok";
    public static final String STATUS_MISSING = "missing";
    public static final Set<String> STATUSES = Set.of(STATUS_OK, STATUS_MISSING);

    /** Metrics that must be present for an {@code ok} project. */
    public static final Set<String> REQUIRED_METRICS = Set.of(CoverageConstants.METRIC_LINES,
            CoverageConstants.METRIC_BRANCHES);
    /** Metrics that may be present (a figure) or null. */
    public static final Set<String> OPTIONAL_METRICS = Set.of("statements", "functions", "methods", "instructions", "classes");

    private CoverageConstants() {
    }

    /* Field names of the uploaded coverage document read by more than one class. */
    public static final String FIELD_THRESHOLDS = "thresholds";
    public static final String FIELD_FLOOR = "floor";
    public static final String FIELD_TARGET = "target";
    public static final String FIELD_PROJECTS = "projects";
    public static final String FIELD_STATUS = "status";
    public static final String FIELD_METRICS = "metrics";
    public static final String FIELD_PCT = "pct";
    public static final String FIELD_SOURCE = "source";
    public static final String FIELD_GIT_BRANCH = "gitBranch";
    public static final String FIELD_GIT_COMMIT = "gitCommit";
    public static final String METRIC_LINES = "lines";
    public static final String METRIC_BRANCHES = "branches";

    /** Most run ids one retention query returns. */
    public static final int MAX_RUN_IDS = 5000;
}
