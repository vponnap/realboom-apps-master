package com.railcab.train.reportjob.repository;

import com.railcab.train.common.PageResult;
import com.railcab.train.reportjob.ReportJobStatus;
import com.railcab.train.reportjob.persistence.ReportJob;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/** Persistence port for {@link ReportJob} and its stored result file. */
public interface ReportJobRepository {

    /**
     * Inserts (no id) or updates (optimistic lock) a job.
     *
     * @param job the job
     * @return the saved job, with id and version
     */
    ReportJob save(ReportJob job);

    /**
     * @param id the job id
     * @return the job, if any
     */
    Optional<ReportJob> findById(Long id);

    /**
     * Jobs of one requester, newest first.
     *
     * @param requestedBy UAM id of the requester
     * @param page        zero-based page
     * @param size        page size (capped by the adapter)
     * @return the page
     */
    PageResult<ReportJob> findByRequestedBy(String requestedBy, int page, int size);

    /**
     * @param requestedBy UAM id of the requester
     * @return how many of the requester's jobs are QUEUED or RUNNING
     */
    long countActiveByRequestedBy(String requestedBy);

    /**
     * Atomically moves a job from QUEUED to RUNNING. Exactly one caller wins, on any instance.
     *
     * @param id  the job id
     * @param now the start time
     * @return true when this caller now owns the job
     */
    boolean claim(Long id, OffsetDateTime now);

    /**
     * Jobs in a status that were last updated before the cutoff, oldest first.
     *
     * @param status the status
     * @param cutoff the latest update time
     * @param limit  most rows returned
     * @return the jobs
     */
    List<ReportJob> findByStatusUpdatedBefore(ReportJobStatus status, OffsetDateTime cutoff, int limit);

    /**
     * COMPLETED or FAILED jobs whose retention has passed, oldest first.
     *
     * @param now   the current time
     * @param limit most rows returned
     * @return the jobs
     */
    List<ReportJob> findDueForExpiry(OffsetDateTime now, int limit);

    /**
     * Deletes a job and its result; a missing id is ignored.
     *
     * @param id the job id
     */
    void deleteById(Long id);

    /**
     * Stores (or replaces) the file of a job.
     *
     * @param jobId   the job id
     * @param content the file bytes
     */
    void saveResult(Long jobId, byte[] content);

    /**
     * @param jobId the job id
     * @return the stored file, if any
     */
    Optional<byte[]> findResult(Long jobId);

    /**
     * Deletes the stored file of a job; a missing file is ignored.
     *
     * @param jobId the job id
     */
    void deleteResult(Long jobId);
}
