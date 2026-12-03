package com.railcab.train.reportjob.persistence.mongo;

import com.railcab.train.reportjob.ReportJobConstants;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

/** MongoDB representation of a {@code ReportJobResult} (collection {@code report_job_results}); capped well below the 16 MB document limit. */
@Document(collection = ReportJobConstants.RESULT_COLLECTION)
@Getter
@Setter
public class ReportJobResultDocument {

    /** The job id. */
    @Id
    private Long jobId;

    @Field("content")
    private byte[] content;
}
