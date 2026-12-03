package com.railcab.wallet.adapter.in.scheduler;

import com.railcab.wallet.application.SettlementReportService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Scheduler adapter of the stale-settlement report (once a day by default); the lease is taken inside the use case, so only one
 * instance runs it. Switched off with {@code railcab.wallet.jobs.enabled=false}.
 */
@Component
@ConditionalOnProperty(prefix = "railcab.wallet.jobs", name = "enabled", havingValue = "true", matchIfMissing = true)
public class SettlementReportJob {

    private static final Logger log = LoggerFactory.getLogger(SettlementReportJob.class);

    private final SettlementReportService report;

    public SettlementReportJob(SettlementReportService report) {
        this.report = report;
    }

    /** Daily report of sales still waiting for their money. */
    @Scheduled(cron = "${railcab.wallet.settlement.report-cron:0 15 3 * * *}", zone = "UTC")
    public void report() {
        try {
            report.runScheduled();
        } catch (RuntimeException e) {
            log.error("wallet.job.settlement-report.failed reason={}", e.getClass().getSimpleName(), e);
        }
    }
}
