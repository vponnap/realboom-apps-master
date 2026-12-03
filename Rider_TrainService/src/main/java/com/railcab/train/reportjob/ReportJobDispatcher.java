package com.railcab.train.reportjob;

/** Hands a QUEUED job to a worker. Bounded: when every worker is busy the job simply stays QUEUED. */
public interface ReportJobDispatcher {

    /**
     * @param jobId the job to run
     * @return true when a worker accepted it; false when all workers are busy (the sweep retries later)
     */
    boolean dispatch(long jobId);
}
