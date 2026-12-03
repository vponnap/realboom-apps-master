package com.railcab.train.reconciliation;

import com.railcab.train.lock.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import static com.railcab.train.reconciliation.ReconciliationConstants.LOCK_MARGIN_MS;
import static com.railcab.train.reconciliation.ReconciliationConstants.LOCK_NAME;

/**
 * The scheduled trigger of reconciliation. Each tick: skip when disabled or paused on this instance; take the
 * database lease so only one instance runs the cycle; run it; release the lease. The tick delay is
 * {@code railcab.train.reconciliation.interval-ms}, measured from the end of the previous run.
 */
@Component
public class ReconciliationJob {

    private static final Logger log = LoggerFactory.getLogger(ReconciliationJob.class);

    private final TrainReconciliationService service;
    private final SchedulerLock lock;
    private final ReconciliationMetrics metrics;
    private final long leaseMs;

    /**
     * Creates the job.
     *
     * @param service    the reconciliation logic
     * @param lock       cross-instance lease
     * @param metrics    counters
     * @param intervalMs the configured interval; the lease lasts a little longer than it
     */
    public ReconciliationJob(TrainReconciliationService service, SchedulerLock lock, ReconciliationMetrics metrics,
                             @Value("${railcab.train.reconciliation.interval-ms:60000}") long intervalMs) {
        this.service = service;
        this.lock = lock;
        this.metrics = metrics;
        this.leaseMs = intervalMs + LOCK_MARGIN_MS;
    }

    /** One scheduled tick. */
    @Scheduled(fixedDelayString = "${railcab.train.reconciliation.interval-ms:60000}")
    public void tick() {
        if (!service.isRunning()) {
            return;
        }
        if (!lock.tryAcquire(LOCK_NAME, leaseMs)) {
            metrics.skippedRun();
            log.debug("train.reconciliation.skipped another instance holds the lease");
            return;
        }
        try {
            service.runCycle();
        } catch (RuntimeException e) {
            log.error("train.reconciliation.cycle-failed reason={}", e.getClass().getSimpleName());
        } finally {
            lock.release(LOCK_NAME);
        }
    }
}
