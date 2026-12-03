package com.railcab.train.reportjob.persistence.mongo;

import org.springframework.data.mongodb.core.index.Indexed;
import com.railcab.train.reportjob.ReportJobConstants;
import com.railcab.train.reportjob.ReportJobFormat;
import com.railcab.train.reportjob.ReportJobKind;
import com.railcab.train.reportjob.ReportJobStatus;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import java.time.Instant;
import java.time.LocalDate;

/** MongoDB representation of a {@code ReportJob} (collection {@code report_jobs}). */
@Document(collection = ReportJobConstants.JOB_COLLECTION)
@CompoundIndexes({
        @CompoundIndex(name = "ix_report_jobs_status_updated", def = "{'status': 1, 'updated_at': 1}"),
        @CompoundIndex(name = "ix_report_jobs_requester", def = "{'requested_by': 1, 'created_at': -1}"),
        @CompoundIndex(name = "ix_report_jobs_expiry", def = "{'status': 1, 'expires_at': 1}")
})
@Getter
@Setter
public class ReportJobDocument {

    /** Surrogate key from the {@code report_jobs} sequence. */
    @Id
    private Long id;

    /** Organization the record belongs to; absent for records stored before organizations. */
    @Indexed(name = "idx_report_jobs_tenant")
    @Field("tenant_id")
    private String tenantId;

    @Version
    private Long version;

    @Field("kind")
    private ReportJobKind kind;

    @Field("format")
    private ReportJobFormat format;

    @Field("from_date")
    private LocalDate fromDate;

    @Field("to_date")
    private LocalDate toDate;

    @Field("grouping")
    private String grouping;

    @Field("status")
    private ReportJobStatus status;

    @Field("requested_by")
    private String requestedBy;

    @Field("created_at")
    private Instant createdAt;

    @Field("updated_at")
    private Instant updatedAt;

    @Field("started_at")
    private Instant startedAt;

    @Field("completed_at")
    private Instant completedAt;

    @Field("expires_at")
    private Instant expiresAt;

    @Field("result_file_name")
    private String resultFileName;

    @Field("result_content_type")
    private String resultContentType;

    @Field("result_size_bytes")
    private Long resultSizeBytes;

    @Field("failure_reason")
    private String failureReason;
}
