package com.railcab.train.reportjob.persistence;

import com.railcab.train.reportjob.ReportJobConstants;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** The generated file of a job (table {@code report_job_results}, keyed by the job id). */
@Entity
@Table(name = "report_job_results")
@Getter
@Setter
public class ReportJobResult {

    /** Id of the job this file belongs to. */
    @Id
    @Column(name = "job_id")
    private Long jobId;

    @JdbcTypeCode(SqlTypes.VARBINARY)
    @Column(name = "content", nullable = false, length = ReportJobConstants.RESULT_COLUMN_LENGTH)
    private byte[] content;
}
