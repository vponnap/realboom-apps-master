package com.railcab.train.reportjob;

import com.railcab.train.lock.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Scheduled trigger of {@link ReportJobMaintenance}. Each tick takes the database lease so only one instance sweeps,
 * sweeps, and releases the lease. Off with {@code railcab.train.report-jobs.enabled=false}.
 */
@Component
@ConditionalOnProperty(prefix = "railcab.train.report-jobs", name = "enabled", havingValue = "true", matchIfMissing = true)
public class ReportJobScheduler {

    private static final Logger log = LoggerFactory.getLogger(ReportJobScheduler.class);

    private final ReportJobMaintenance maintenance;
    private final SchedulerLock lock;
    private final long leaseMs;

    /**
     * @param maintenance the sweep
     * @param lock        cross-instance lease
     * @param properties  settings (the lease outlasts one sweep interval)
     */
    public ReportJobScheduler(ReportJobMaintenance maintenance, SchedulerLock lock, ReportJobProperties properties) {
        this.maintenance = maintenance;
        this.lock = lock;
        this.leaseMs = properties.maintenanceInterval().toMillis() + ReportJobConstants.LOCK_MARGIN_MS;
    }

    /** One scheduled tick. */
    @Scheduled(fixedDelayString = "${railcab.train.report-jobs.maintenance-interval:30s}")
    public void tick() {
        if (!lock.tryAcquire(ReportJobConstants.LOCK_NAME, leaseMs)) {
            log.debug("train.report-job.sweep-skipped another instance holds the lease");
            return;
        }
        try {
            maintenance.sweep();
        } catch (RuntimeException e) {
            log.error("train.report-job.sweep-failed reason={}", e.getClass().getSimpleName());
        } finally {
            lock.release(ReportJobConstants.LOCK_NAME);
        }
    }
}
