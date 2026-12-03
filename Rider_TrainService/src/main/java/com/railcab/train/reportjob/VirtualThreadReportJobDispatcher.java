package com.railcab.train.reportjob;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * Runs jobs on virtual threads, at most {@code max-concurrent} at a time. There is no queue in memory: when every
 * permit is taken {@link #dispatch} returns false and the job stays QUEUED in the database for the maintenance sweep,
 * so nothing unbounded builds up and nothing is lost on restart.
 */
@Component
public class VirtualThreadReportJobDispatcher implements ReportJobDispatcher {

    private static final Logger log = LoggerFactory.getLogger(VirtualThreadReportJobDispatcher.class);

    private final ReportJobRunner runner;
    private final Semaphore permits;
    private final ExecutorService executor =
            Executors.newThreadPerTaskExecutor(Thread.ofVirtual().name("report-job-", 0).factory());

    /**
     * @param runner     runs one job
     * @param properties settings (the concurrency limit)
     */
    public VirtualThreadReportJobDispatcher(ReportJobRunner runner, ReportJobProperties properties) {
        this.runner = runner;
        this.permits = new Semaphore(properties.maxConcurrent());
    }

    @Override
    public boolean dispatch(long jobId) {
        if (!permits.tryAcquire()) {
            return false;
        }
        try {
            executor.execute(() -> {
                try {
                    runner.run(jobId);
                } finally {
                    permits.release();
                }
            });
            return true;
        } catch (RejectedExecutionException e) {
            permits.release();
            return false;
        }
    }

    /** Stops accepting jobs and gives running ones a short time to finish; the rest are failed by the sweep later. */
    @PreDestroy
    void shutdown() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(ReportJobConstants.DISPATCHER_SHUTDOWN_WAIT_SECONDS, TimeUnit.SECONDS)) {
                log.warn("train.report-job.shutdown-with-running-jobs");
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            executor.shutdownNow();
        }
    }
}
