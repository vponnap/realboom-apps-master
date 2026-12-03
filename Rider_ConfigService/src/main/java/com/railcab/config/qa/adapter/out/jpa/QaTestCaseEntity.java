package com.railcab.config.qa.adapter.out.jpa;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

/**
 * A stored test case aggregate (table {@code config_qa_test_case}). Platform-wide: no tenant column. The suites are one
 * text column (comma separated, wrapped in commas so a LIKE finds a whole suite); the history is a JSON column.
 */
@Entity
@Table(name = "config_qa_test_case", uniqueConstraints = @UniqueConstraint(name = "ux_config_qa_test_case_key",
        columnNames = {"workspace", "environment", "test_key"}))
@Getter
@Setter
public class QaTestCaseEntity {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    @Column(name = "workspace", length = 8, nullable = false)
    private String workspace;

    @Column(name = "environment", length = 16, nullable = false)
    private String environment;

    @Column(name = "tc_id", length = 40)
    private String tcId;

    @Column(name = "test_key", length = 300, nullable = false)
    private String testKey;

    @Column(name = "name", length = 500, nullable = false)
    private String name;

    @Column(name = "app", length = 40)
    private String app;

    @Column(name = "module", length = 40, nullable = false)
    private String module;

    @Column(name = "sub_module", length = 120, nullable = false)
    private String subModule;

    @Column(name = "suites", length = 80, nullable = false)
    private String suites;

    @Column(name = "latest_status", length = 16, nullable = false)
    private String latestStatus;

    @Column(name = "run_count", nullable = false)
    private int runCount;

    @Column(name = "pass_count", nullable = false)
    private int passCount;

    @Column(name = "fail_count", nullable = false)
    private int failCount;

    @Column(name = "skip_count", nullable = false)
    private int skipCount;

    @Column(name = "last_duration_ms", nullable = false)
    private long lastDurationMs;

    @Column(name = "last_run_at", nullable = false)
    private Instant lastRunAt;

    @Column(name = "last_run_id", length = 36, nullable = false)
    private String lastRunId;

    @Column(name = "last_release", length = 64, nullable = false)
    private String lastRelease;

    @Column(name = "last_report_url", length = 500)
    private String lastReportUrl;

    @Column(name = "last_failure_message", length = 2000)
    private String lastFailureMessage;

    @Column(name = "failure_category", length = 24)
    private String failureCategory;

    @Column(name = "first_seen_at", nullable = false)
    private Instant firstSeenAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "history", nullable = false)
    private List<Map<String, Object>> history;
}
