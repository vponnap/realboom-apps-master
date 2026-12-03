package com.railcab.train.reportjob;

/** Lifecycle of a report job: QUEUED, RUNNING, then COMPLETED or FAILED, and finally EXPIRED once the result is deleted. */
public enum ReportJobStatus {
    /** Accepted, waiting for a worker. */
    QUEUED,
    /** A worker is generating the report. */
    RUNNING,
    /** The result is stored and can be downloaded until it expires. */
    COMPLETED,
    /** Generation failed; see the failure reason. */
    FAILED,
    /** The retention period passed and the result was deleted. */
    EXPIRED;

    /** @return true when the job is still waiting or running */
    public boolean active() {
        return this == QUEUED || this == RUNNING;
    }
}
