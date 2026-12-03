package com.railcab.train.reportjob.persistence;

import com.railcab.train.reportjob.ReportJobFormat;
import com.railcab.train.reportjob.ReportJobKind;
import com.railcab.train.reportjob.ReportJobStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * One async report job (table {@code report_jobs}). The generated file lives in a separate row
 * ({@link ReportJobResult}) so listing jobs never reads file contents. {@link #version} gives optimistic locking.
 */
@Entity
@Table(name = "report_jobs")
@Getter
@Setter
public class ReportJob {

    /** Surrogate key. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Organization the record belongs to; null for records stored before organizations (V7 migration). */
    @Column(name = "tenant_id", length = 64)
    private String tenantId;

    /** Optimistic lock. */
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 30)
    private ReportJobKind kind;

    @Enumerated(EnumType.STRING)
    @Column(name = "format", nullable = false, length = 10)
    private ReportJobFormat format;

    /** First day reported (resolved at submit time). */
    @Column(name = "from_date", nullable = false)
    private LocalDate fromDate;

    /** Last day reported (resolved at submit time). */
    @Column(name = "to_date", nullable = false)
    private LocalDate toDate;

    /** {@code daily} or {@code monthly}. */
    @Column(name = "grouping", nullable = false, length = 10)
    private String grouping;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ReportJobStatus status;

    /** UAM id of the admin that asked for the report. */
    @Column(name = "requested_by", nullable = false, length = 64)
    private String requestedBy;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @Column(name = "started_at")
    private OffsetDateTime startedAt;

    @Column(name = "completed_at")
    private OffsetDateTime completedAt;

    /** When the result stops being downloadable; set once the job is finished. */
    @Column(name = "expires_at")
    private OffsetDateTime expiresAt;

    @Column(name = "result_file_name", length = 120)
    private String resultFileName;

    @Column(name = "result_content_type", length = 60)
    private String resultContentType;

    @Column(name = "result_size_bytes")
    private Long resultSizeBytes;

    /** Short, user-safe reason of a FAILED job. */
    @Column(name = "failure_reason", length = 200)
    private String failureReason;
}
