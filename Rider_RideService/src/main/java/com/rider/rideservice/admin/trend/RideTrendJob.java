package com.rider.rideservice.admin.trend;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * The scheduled triggers of the daily ride rollup. Every run takes the ShedLock lease first, so with several instances only one
 * does the work; a database problem is logged and the round skipped. Switch the whole thing off with
 * {@code rider.admin.rides-trend.rollup.enabled=false}: the trend then reads the rides directly.
 */
@Component
@ConditionalOnProperty(prefix = "rider.admin.rides-trend.rollup", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RideTrendJob {

    private static final Logger log = LoggerFactory.getLogger(RideTrendJob.class);

    private final RideTrendService service;

    /** @param service the rollup logic */
    public RideTrendJob(RideTrendService service) {
        this.service = service;
    }

    /** The regular run: the latest days, which are the only ones that can still change. */
    @Scheduled(fixedDelayString = "${rider.admin.rides-trend.rollup.interval-ms:300000}",
            initialDelayString = "${rider.admin.rides-trend.rollup.initial-delay-ms:60000}")
    @SchedulerLock(name = RideTrendConstants.LOCK_NAME, lockAtMostFor = "PT4M", lockAtLeastFor = "PT30S")
    public void recent() {
        guarded("recent", service::rebuildRecent);
    }

    /** The nightly run: the whole window, which also corrects anything the regular runs could not see. */
    @Scheduled(cron = "${rider.admin.rides-trend.rollup.nightly-cron:0 20 3 * * *}", zone = "${railcab.time.legacy-zone:Asia/Kolkata}")
    @SchedulerLock(name = RideTrendConstants.LOCK_NAME, lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void nightly() {
        guarded("nightly", service::rebuildAll);
    }

    /**
     * Fills an empty or short table soon after start-up and keeps checking, so a deployment that has just been given this feature
     * (or whose table was emptied) is backfilled without anyone running anything.
     */
    @Scheduled(fixedDelayString = "${rider.admin.rides-trend.rollup.backfill-check-ms:21600000}",
            initialDelayString = "${rider.admin.rides-trend.rollup.backfill-initial-delay-ms:30000}")
    @SchedulerLock(name = RideTrendConstants.LOCK_NAME, lockAtMostFor = "PT10M", lockAtLeastFor = "PT10S")
    public void backfill() {
        guarded("backfill", service::backfillIfNeeded);
    }

    private void guarded(String name, Runnable work) {
        try {
            work.run();
        } catch (RuntimeException e) {
            log.error("ride.daily-stats.failed run={} reason={}", name, e.getClass().getSimpleName());
        }
    }
}
