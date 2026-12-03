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

/** A stored QA run (table {@code config_qa_run}). Platform-wide: no tenant column. Scenarios are a JSON column. */
@Entity
@Table(name = "config_qa_run", uniqueConstraints = @UniqueConstraint(name = "ux_config_qa_run_build_ws",
        columnNames = {"environment", "jenkins_job", "jenkins_build_number", "workspace"}))
@Getter
@Setter
public class QaRunEntity {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    @Column(name = "environment", length = 16, nullable = false)
    private String environment;

    @Column(name = "tags", length = 500, nullable = false)
    private String tags;

    @Column(name = "status", length = 16, nullable = false)
    private String status;

    @Column(name = "total_count", nullable = false)
    private int total;

    @Column(name = "passed_count", nullable = false)
    private int passed;

    @Column(name = "failed_count", nullable = false)
    private int failed;

    @Column(name = "skipped_count", nullable = false)
    private int skipped;

    @Column(name = "duration_ms", nullable = false)
    private long durationMs;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "jenkins_job", length = 200, nullable = false)
    private String jenkinsJob;

    @Column(name = "jenkins_build_number", nullable = false)
    private int jenkinsBuildNumber;

    @Column(name = "jenkins_url", length = 500)
    private String jenkinsUrl;

    @Column(name = "document_id", length = 100)
    private String documentId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "release_name", length = 64, nullable = false)
    private String release;

    @Column(name = "suite", length = 16, nullable = false)
    private String suite;

    @Column(name = "workspace", length = 8, nullable = false)
    private String workspace;

    @Column(name = "test_set_id", length = 36)
    private String testSetId;

    @Column(name = "triggered_by", length = 100)
    private String triggeredBy;

    @Column(name = "report_url", length = 500)
    private String reportUrl;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "scenarios", nullable = false)
    private List<Map<String, Object>> scenarios;
}
