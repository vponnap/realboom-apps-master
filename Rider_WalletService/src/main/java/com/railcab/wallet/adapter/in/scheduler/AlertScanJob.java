package com.railcab.wallet.adapter.in.scheduler;

import com.railcab.wallet.application.AlertService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Scheduler adapter of the alert scan; switched off with {@code railcab.wallet.jobs.enabled=false}. */
@Component
@ConditionalOnProperty(prefix = "railcab.wallet.jobs", name = "enabled", havingValue = "true", matchIfMissing = true)
public class AlertScanJob {
    private static final Logger log = LoggerFactory.getLogger(AlertScanJob.class);

    private final AlertService alerts;

    public AlertScanJob(AlertService alerts) {
        this.alerts = alerts;
    }

    @Scheduled(initialDelayString = "${railcab.wallet.alerts.scan-interval-ms:300000}",
            fixedDelayString = "${railcab.wallet.alerts.scan-interval-ms:300000}")
    public void scan() {
        try {
            alerts.scanScheduled();
        } catch (RuntimeException e) {
            log.error("wallet.job.alert-scan.failed reason={}", e.getClass().getSimpleName(), e);
        }
    }
}
