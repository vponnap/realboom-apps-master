package com.railcab.train.admin.dashboard.rollup;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.railcab.train.lock.SchedulerLock;

/**
 * The scheduled triggers of the dashboard rollup. Every run takes the database lease first, so with several instances only one
 * does the work; a database problem or a taken lease means the round is skipped, never run unprotected. Switch the whole thing off
 * with {@code railcab.train.dashboard.rollup.enabled=false}: the dashboard then reads the bookings directly, as before. It exists
 * only on PostgreSQL, where its service does (in Mongo mode the dashboard always reads the bookings directly).
 */
@Component
@ConditionalOnExpression("'${railcab.train.persistence.type:}' == 'postgres' and '${railcab.train.dashboard.rollup.enabled:true}' == 'true'")
public class TrainDashboardRollupJob {

    private static final Logger log = LoggerFactory.getLogger(TrainDashboardRollupJob.class);

    private final TrainDashboardRollupService service;
    private final SchedulerLock lock;
    private final long leaseMs;

    /**
     * @param service    the rollup logic
     * @param lock       cross-instance lease
     * @param intervalMs how often the latest days are recomputed; the lease lasts a little longer
     */
    public TrainDashboardRollupJob(TrainDashboardRollupService service, SchedulerLock lock,
            @Value("${railcab.train.dashboard.rollup.interval-ms:300000}") long intervalMs) {
        this.service = service;
        this.lock = lock;
        this.leaseMs = intervalMs + RollupConstants.LOCK_MARGIN_MS;
    }

    /** Fills an empty or short table once the application is up, without delaying start-up. */
    @EventListener(ApplicationReadyEvent.class)
    public void backfillOnStart() {
        guarded("backfill", () -> service.backfillIfNeeded());
    }

    /** The regular run: the latest days. */
    @Scheduled(fixedDelayString = "${railcab.train.dashboard.rollup.interval-ms:300000}", initialDelayString = "${railcab.train.dashboard.rollup.interval-ms:300000}")
    public void recent() {
        guarded("recent", () -> service.rebuildRecent());
    }

    /** The nightly run: the whole window, which also corrects anything the regular runs could not see. */
    @Scheduled(cron = "${railcab.train.dashboard.rollup.nightly-cron:0 15 3 * * *}", zone = "${railcab.train.admin.zone:Asia/Kolkata}")
    public void nightly() {
        guarded("nightly", () -> service.rebuildAll());
    }

    private void guarded(String name, Runnable work) {
        if (!lock.tryAcquire(RollupConstants.LOCK_NAME, leaseMs)) {
            log.debug("train.dashboard.rollup.skipped run={} another instance holds the lease", name);
            return;
        }
        try {
            work.run();
        } catch (RuntimeException e) {
            log.error("train.dashboard.rollup.failed run={} reason={}", name, e.getClass().getSimpleName());
        } finally {
            lock.release(RollupConstants.LOCK_NAME);
        }
    }
}
