package com.railcab.train.reportjob;

import com.railcab.train.security.TenantAccess;
import com.railcab.train.common.TrainException;
import com.railcab.train.reportjob.persistence.ReportJob;
import com.railcab.train.reportjob.repository.ReportJobRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Optional;

/**
 * Runs one job on a worker thread: claim it (only one instance can), render the report, store the file, mark the job
 * COMPLETED or FAILED. It never throws; every failure ends as a FAILED job with a short user-safe reason.
 */
@Component
public class ReportJobRunner {

    private static final Logger log = LoggerFactory.getLogger(ReportJobRunner.class);

    private final ReportJobRepository jobs;
    private final ReportJobRenderer renderer;
    private final ReportJobProperties properties;
    private final Clock clock;

    /**
     * @param jobs       job persistence
     * @param renderer   report generation
     * @param properties settings
     * @param clock      time source
     */
    public ReportJobRunner(ReportJobRepository jobs, ReportJobRenderer renderer, ReportJobProperties properties,
                           Clock clock) {
        this.jobs = jobs;
        this.renderer = renderer;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * @param jobId the job to run; ignored when it is not QUEUED any more (another worker has it)
     */
    public void run(long jobId) {
        try {
            if (!jobs.claim(jobId, OffsetDateTime.now(clock))) {
                return;
            }
            Optional<ReportJob> claimed = jobs.findById(jobId);
            if (claimed.isEmpty()) {
                return;
            }
            execute(claimed.get());
        } catch (RuntimeException e) {
            log.error("train.report-job.run-failed id={} reason={}", jobId, e.getClass().getSimpleName());
        }
    }

    private void execute(ReportJob job) {
        try {
            // The report reads bookings, so it runs with the scope of the user who asked for it.
            byte[] content = TenantAccess.callAs(TenantAccess.userScope(job.getTenantId()), () -> renderer.render(job));
            if (content.length > properties.maxResultBytes()) {
                finish(job, ReportJobStatus.FAILED, null, ReportJobConstants.TOO_LARGE_FAILURE);
                return;
            }
            jobs.saveResult(job.getId(), content);
            finish(job, ReportJobStatus.COMPLETED, content, null);
        } catch (TrainException e) {
            finish(job, ReportJobStatus.FAILED, null, e.getMessage());
        } catch (RuntimeException e) {
            log.error("train.report-job.generation-failed id={} kind={} reason={}", job.getId(), job.getKind(),
                    e.getClass().getSimpleName());
            finish(job, ReportJobStatus.FAILED, null, ReportJobConstants.GENERIC_FAILURE);
        }
    }

    private void finish(ReportJob job, ReportJobStatus status, byte[] content, String failure) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        job.setStatus(status);
        job.setUpdatedAt(now);
        job.setCompletedAt(now);
        job.setExpiresAt(now.plus(properties.retention()));
        if (content != null) {
            job.setResultFileName(fileName(job));
            job.setResultContentType(job.getFormat().contentType());
            job.setResultSizeBytes((long) content.length);
        }
        if (failure != null) {
            job.setFailureReason(failure.length() > ReportJobConstants.MAX_FAILURE_REASON_LENGTH
                    ? failure.substring(0, ReportJobConstants.MAX_FAILURE_REASON_LENGTH) : failure);
        }
        jobs.save(job);
        log.info("train.report-job.finished id={} status={}", job.getId(), status);
    }

    private static String fileName(ReportJob job) {
        return ReportJobConstants.FILE_NAME_PREFIX + "-" + job.getKind().name().toLowerCase(java.util.Locale.ROOT)
                .replace('_', '-') + "-" + job.getFromDate() + "-" + job.getToDate() + "."
                + job.getFormat().extension();
    }
}
