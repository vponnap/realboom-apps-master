package com.railcab.franchise.adapter.in.scheduler;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.railcab.franchise.application.DemandAlertService;
import com.railcab.franchise.config.DemandAlertProperties;

/**
 * Runs the demand alert every hour while {@code franchise.demand-alert.enabled} is on (off by default). Safe on several
 * instances: each place is claimed in the database before its alert is sent.
 */
@Component
class DemandAlertJob {

    private static final Logger log = LoggerFactory.getLogger(DemandAlertJob.class);

    private final DemandAlertService alerts;
    private final DemandAlertProperties properties;

    DemandAlertJob(DemandAlertService alerts, DemandAlertProperties properties) {
        this.alerts = alerts;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${franchise.demand-alert.interval-ms:3600000}", initialDelayString = "${franchise.demand-alert.initial-delay-ms:120000}")
    void run() {
        if (!properties.enabled()) {
            return;
        }
        try {
            int sent = alerts.run();
            if (sent > 0) {
                log.info("franchise.demand-alert.sent count={}", sent);
            }
        } catch (RuntimeException e) {
            // The next run tries again; nothing was claimed for a place whose alert was not reached.
            log.warn("franchise.demand-alert.run-failed reason={}", e.getMessage());
        }
    }
}
