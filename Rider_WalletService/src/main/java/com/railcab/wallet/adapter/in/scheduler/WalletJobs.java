package com.railcab.wallet.adapter.in.scheduler;

import com.railcab.wallet.application.HoldExpiryService;
import com.railcab.wallet.application.ReconciliationService;
import com.railcab.wallet.application.WalletTrendService;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Scheduler adapter for the hold-expiry and nightly reconciliation jobs. Each job takes its {@code SchedulerLock}
 * lease inside the use case, so only one instance runs it. Switch both off with
 * {@code railcab.wallet.jobs.enabled=false} (tests do).
 */
@Component
@ConditionalOnProperty(prefix = "railcab.wallet.jobs", name = "enabled", havingValue = "true", matchIfMissing = true)
public class WalletJobs {

    private static final Logger log = LoggerFactory.getLogger(WalletJobs.class);

    private final HoldExpiryService holdExpiry;
    private final ReconciliationService reconciliation;
    private final WalletTrendService trend;

    public WalletJobs(HoldExpiryService holdExpiry, ReconciliationService reconciliation, WalletTrendService trend) {
        this.holdExpiry = holdExpiry;
        this.reconciliation = reconciliation;
        this.trend = trend;
    }

    /** Releases expired holds. */
    @Scheduled(initialDelayString = "${railcab.wallet.holds.expiry-interval-ms:60000}",
            fixedDelayString = "${railcab.wallet.holds.expiry-interval-ms:60000}")
    public void expireHolds() {
        try {
            holdExpiry.runScheduled();
        } catch (RuntimeException e) {
            log.error("wallet.job.hold-expiry.failed reason={}", e.getClass().getSimpleName(), e);
        }
    }

    /** Nightly ledger reconciliation. */
    @Scheduled(cron = "${railcab.wallet.reconciliation.cron:0 30 2 * * *}", zone = "UTC")
    public void reconcile() {
        try {
            reconciliation.runScheduled();
        } catch (RuntimeException e) {
            log.error("wallet.job.reconciliation.failed reason={}", e.getClass().getSimpleName(), e);
        }
    }

    /** Fills the daily dashboard numbers once the application is up when the table holds fewer days than the longest trend needs. */
    @EventListener(ApplicationReadyEvent.class)
    public void backfillDailyStats() {
        run("daily-stats-backfill", trend::runScheduledBackfill);
    }

    /** Recomputes the latest days of the daily dashboard numbers. */
    @Scheduled(initialDelayString = "${railcab.wallet.stats.interval-ms:300000}", fixedDelayString = "${railcab.wallet.stats.interval-ms:300000}")
    public void rollupRecentDays() {
        run("daily-stats-recent", trend::runScheduledRecent);
    }

    /** Nightly: rebuilds the whole window of the daily dashboard numbers, correcting anything the regular runs could not see. */
    @Scheduled(cron = "${railcab.wallet.stats.nightly-cron:0 45 2 * * *}", zone = "UTC")
    public void rollupAllDays() {
        run("daily-stats-nightly", trend::runScheduledAll);
    }

    private void run(String name, java.util.function.IntSupplier job) {
        try {
            job.getAsInt();
        } catch (RuntimeException e) {
            log.error("wallet.job.{}.failed reason={}", name, e.getClass().getSimpleName(), e);
        }
    }
}
