package com.railcab.config.coverage.adapter.out.jpa;

import java.time.Instant;
import java.util.Map;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * A stored coverage run (table {@code config_coverage_run}). Platform-wide data: no tenant column. The document is
 * a JSON column (jsonb on PostgreSQL).
 */
@Entity
@Table(name = "config_coverage_run")
@Getter
@Setter
public class CoverageRunEntity {

    @Id
    @Column(name = "run_id", length = 36, nullable = false)
    private String runId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "uploaded_by", length = 64, nullable = false)
    private String uploadedBy;

    @Column(name = "git_branch", length = 200)
    private String gitBranch;

    @Column(name = "git_commit", length = 200)
    private String gitCommit;

    @Column(name = "project_count", nullable = false)
    private int projectCount;

    @Column(name = "ok_count", nullable = false)
    private int okCount;

    @Column(name = "missing_count", nullable = false)
    private int missingCount;

    @Column(name = "below_floor_count", nullable = false)
    private int belowFloorCount;

    @Column(name = "at_target_count", nullable = false)
    private int atTargetCount;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "document", nullable = false)
    private Map<String, Object> document;
}
