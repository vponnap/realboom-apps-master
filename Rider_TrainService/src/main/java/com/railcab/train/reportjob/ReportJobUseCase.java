package com.railcab.train.reportjob;

import com.railcab.train.common.PageResult;
import com.railcab.train.reportjob.dto.ReportJobDownload;
import com.railcab.train.reportjob.dto.ReportJobItem;
import com.railcab.train.reportjob.dto.SubmitReportJobRequest;

/** Async report jobs: submit, poll, list and download. A user only ever sees their own jobs. */
public interface ReportJobUseCase {

    /**
     * Accepts a report job and starts it in the background.
     *
     * @param request the report to generate
     * @param userId  UAM id of the caller
     * @return the QUEUED job
     */
    ReportJobItem submit(SubmitReportJobRequest request, String userId);

    /**
     * @param id     job id
     * @param userId UAM id of the caller
     * @return the job (404 when it does not exist or is someone else's)
     */
    ReportJobItem get(long id, String userId);

    /**
     * @param userId   UAM id of the caller
     * @param page     one-based page
     * @param pageSize page size
     * @return the caller's jobs, newest first
     */
    PageResult<ReportJobItem> list(String userId, int page, int pageSize);

    /**
     * @param id     job id
     * @param userId UAM id of the caller
     * @return the finished file; 409 while the job is not finished or failed, 410 once expired
     */
    ReportJobDownload download(long id, String userId);
}
