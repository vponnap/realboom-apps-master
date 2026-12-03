package com.railcab.train.reportjob;

import com.railcab.train.reportjob.persistence.ReportJob;
import com.railcab.train.reportjob.repository.ReportJobRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.OffsetDateTime;

/**
 * One sweep over the job table: fail jobs whose worker vanished, dispatch jobs that never started, delete results
 * past their retention and purge old expired rows. Every step is idempotent, so a repeated or concurrent sweep is
 * harmless; {@link ReportJobScheduler} still holds a lease so normally only one instance sweeps.
 */
@Component
public class ReportJobMaintenance {

    private static final Logger log = LoggerFactory.getLogger(ReportJobMaintenance.class);

    private final ReportJobRepository jobs;
    private final ReportJobDispatcher dispatcher;
    private final ReportJobProperties properties;
    private final Clock clock;

    /**
     * @param jobs       job persistence
     * @param dispatcher worker hand-off
     * @param properties settings
     * @param clock      time source
     */
    public ReportJobMaintenance(ReportJobRepository jobs, ReportJobDispatcher dispatcher,
                                ReportJobProperties properties, Clock clock) {
        this.jobs = jobs;
        this.dispatcher = dispatcher;
        this.properties = properties;
        this.clock = clock;
    }

    /** Runs all four steps once. */
    public void sweep() {
        OffsetDateTime now = OffsetDateTime.now(clock);
        int batch = properties.batchSize();
        failStale(now, batch);
        dispatchQueued(now, batch);
        expire(now, batch);
        purge(now, batch);
    }

    private void failStale(OffsetDateTime now, int batch) {
        for (ReportJob job : jobs.findByStatusUpdatedBefore(ReportJobStatus.RUNNING,
                now.minus(properties.staleAfter()), batch)) {
            guarded(job, "fail-stale", () -> {
                job.setStatus(ReportJobStatus.FAILED);
                job.setFailureReason(ReportJobConstants.INTERRUPTED_FAILURE);
                job.setUpdatedAt(now);
                job.setCompletedAt(now);
                job.setExpiresAt(now.plus(properties.retention()));
                jobs.save(job);
            });
        }
    }

    private void dispatchQueued(OffsetDateTime now, int batch) {
        for (ReportJob job : jobs.findByStatusUpdatedBefore(ReportJobStatus.QUEUED,
                now.minus(properties.queuedGrace()), batch)) {
            if (!dispatcher.dispatch(job.getId())) {
                return;
            }
        }
    }

    private void expire(OffsetDateTime now, int batch) {
        for (ReportJob job : jobs.findDueForExpiry(now, batch)) {
            guarded(job, "expire", () -> {
                jobs.deleteResult(job.getId());
                job.setStatus(ReportJobStatus.EXPIRED);
                job.setUpdatedAt(now);
                jobs.save(job);
            });
        }
    }

    private void purge(OffsetDateTime now, int batch) {
        for (ReportJob job : jobs.findByStatusUpdatedBefore(ReportJobStatus.EXPIRED,
                now.minus(properties.purgeAfter()), batch)) {
            guarded(job, "purge", () -> jobs.deleteById(job.getId()));
        }
    }

    private static void guarded(ReportJob job, String step, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException e) {
            log.warn("train.report-job.maintenance-failed step={} id={} reason={}", step, job.getId(),
                    e.getClass().getSimpleName());
        }
    }
}
