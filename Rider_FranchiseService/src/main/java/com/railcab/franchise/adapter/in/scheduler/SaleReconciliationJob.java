package com.railcab.franchise.adapter.in.scheduler;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.railcab.franchise.application.SaleReconciliationService;
import com.railcab.franchise.config.SaleReconciliationProperties;
import com.railcab.franchise.config.WalletProperties;

/**
 * Runs the nightly Franchise-Wallet sale reconciliation at {@code franchise.sale-reconciliation.cron} (default 03:00 UTC, the same
 * for every organization), while it and the wallet are on. Safe on several instances: each (organization, day) is claimed in the
 * database under a lease before it is checked.
 */
@Component
class SaleReconciliationJob {

    private static final Logger log = LoggerFactory.getLogger(SaleReconciliationJob.class);

    private final SaleReconciliationService reconciliation;
    private final SaleReconciliationProperties properties;
    private final WalletProperties wallet;

    SaleReconciliationJob(SaleReconciliationService reconciliation, SaleReconciliationProperties properties, WalletProperties wallet) {
        this.reconciliation = reconciliation;
        this.properties = properties;
        this.wallet = wallet;
    }

    @Scheduled(cron = "${franchise.sale-reconciliation.cron:0 0 3 * * *}", zone = "UTC")
    void run() {
        if (!properties.enabled() || !wallet.enabled()) {
            return;
        }
        try {
            SaleReconciliationService.NightSummary night = reconciliation.runNightly();
            log.info("franchise.sale-reconciliation.night organizations={} checked={} mismatched={} failed={}", night.organizations(),
                    night.checked(), night.mismatched(), night.failed());
        } catch (RuntimeException e) {
            // Every unfinished day stays claimable: its lease runs out and a failed day is retried the next night.
            log.warn("franchise.sale-reconciliation.run-failed reason={}", e.getMessage());
        }
    }
}
