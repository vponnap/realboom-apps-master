package com.railcab.wallet.adapter.in.scheduler;

import com.railcab.wallet.application.CashSaleSettlementService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Scheduler adapter that settles CASH sales whose cash has reached the company (rule in {@link CashSaleSettlementService}); the
 * lease is taken inside the use case. Switched off with {@code railcab.wallet.jobs.enabled=false}.
 */
@Component
@ConditionalOnProperty(prefix = "railcab.wallet.jobs", name = "enabled", havingValue = "true", matchIfMissing = true)
public class CashSaleSettlementJob {

    private static final Logger log = LoggerFactory.getLogger(CashSaleSettlementJob.class);

    private final CashSaleSettlementService settlement;

    public CashSaleSettlementJob(CashSaleSettlementService settlement) {
        this.settlement = settlement;
    }

    @Scheduled(initialDelayString = "${railcab.wallet.settlement.cash-interval-ms:300000}",
            fixedDelayString = "${railcab.wallet.settlement.cash-interval-ms:300000}")
    public void settle() {
        try {
            settlement.runScheduled();
        } catch (RuntimeException e) {
            log.error("wallet.job.cash-sale-settlement.failed reason={}", e.getClass().getSimpleName(), e);
        }
    }
}
