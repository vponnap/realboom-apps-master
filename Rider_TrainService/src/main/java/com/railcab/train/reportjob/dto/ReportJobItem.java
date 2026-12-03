package com.railcab.train.reportjob.dto;

import java.time.OffsetDateTime;

/**
 * A report job as shown to the admin. File contents are never part of it.
 *
 * @param id              job id
 * @param kind            report kind
 * @param format          csv or json
 * @param status          QUEUED, RUNNING, COMPLETED, FAILED or EXPIRED
 * @param from_date       first day reported
 * @param to_date         last day reported
 * @param grouping        daily or monthly
 * @param requested_at    when the job was submitted
 * @param started_at      when a worker picked it up
 * @param completed_at    when it finished
 * @param expires_at      when the result stops being downloadable
 * @param file_name       name of the downloadable file (COMPLETED only)
 * @param size_bytes      size of the file (COMPLETED only)
 * @param failure_reason  why it failed (FAILED only)
 */
public record ReportJobItem(long id, String kind, String format, String status, String from_date, String to_date,
                            String grouping, OffsetDateTime requested_at, OffsetDateTime started_at,
                            OffsetDateTime completed_at, OffsetDateTime expires_at, String file_name,
                            Long size_bytes, String failure_reason) {
}
