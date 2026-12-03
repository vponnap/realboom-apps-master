package com.railcab.train.reportjob;

import com.railcab.train.reportjob.dto.ReportJobItem;
import com.railcab.train.reportjob.persistence.ReportJob;

/** Maps a stored job to its admin view. */
final class ReportJobMapper {

    private ReportJobMapper() {
    }

    /**
     * @param job the stored job
     * @return the view; file details only for a COMPLETED job
     */
    static ReportJobItem toItem(ReportJob job) {
        boolean completed = job.getStatus() == ReportJobStatus.COMPLETED;
        return new ReportJobItem(job.getId(), job.getKind().name().toLowerCase(java.util.Locale.ROOT),
                job.getFormat().name().toLowerCase(java.util.Locale.ROOT), job.getStatus().name(),
                job.getFromDate().toString(), job.getToDate().toString(), job.getGrouping(), job.getCreatedAt(),
                job.getStartedAt(), job.getCompletedAt(), job.getExpiresAt(),
                completed ? job.getResultFileName() : null, completed ? job.getResultSizeBytes() : null,
                job.getStatus() == ReportJobStatus.FAILED ? job.getFailureReason() : null);
    }
}
