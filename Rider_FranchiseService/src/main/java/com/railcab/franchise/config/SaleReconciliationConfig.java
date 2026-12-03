package com.railcab.franchise.config;

import java.time.Clock;
import java.time.Duration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.railcab.franchise.application.SaleReconciliationService;
import com.railcab.franchise.domain.audit.AuditRecorder;
import com.railcab.franchise.domain.reconciliation.ReconciliationSettings;
import com.railcab.franchise.domain.reconciliation.SaleReconciliationStore;
import com.railcab.franchise.domain.reconciliation.SplitLog;
import com.railcab.franchise.domain.reconciliation.WalletSaleJournals;

/** Wiring of the nightly Franchise-Wallet sale reconciliation. */
@Configuration
public class SaleReconciliationConfig {

    @Bean
    public ReconciliationSettings reconciliationSettings(SaleReconciliationProperties p) {
        return new ReconciliationSettings(p.lookBackDays(), p.retryFailedDays(), p.maxEventsPerDay(), p.maxStoredMismatches(), p.maxOrganizations(),
                p.walletPageSize(), Duration.ofMinutes(p.leaseMinutes()), Duration.ofHours(p.recheckAfterHours()));
    }

    @Bean
    public SaleReconciliationService saleReconciliationService(SplitLog splitLog, WalletSaleJournals wallet, SaleReconciliationStore store,
                                                               AuditRecorder audit, ReconciliationSettings settings, Clock clock) {
        return new SaleReconciliationService(splitLog, wallet, store, audit, settings, clock);
    }
}
