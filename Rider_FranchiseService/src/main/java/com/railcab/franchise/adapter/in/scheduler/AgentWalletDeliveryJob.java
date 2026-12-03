package com.railcab.franchise.adapter.in.scheduler;

import com.railcab.franchise.application.AgentWalletService;
import com.railcab.franchise.config.AgentWalletProperties;
import com.railcab.franchise.config.WalletProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Sends the pending agent wallet allocations to Rider_WalletService every few seconds, while wallet crediting is on. Safe on
 * several instances: each run claims its rows under a lease, and the wallet takes one credit per membership.
 */
@Component
class AgentWalletDeliveryJob {

    private static final Logger log = LoggerFactory.getLogger(AgentWalletDeliveryJob.class);

    private final AgentWalletService allocations;
    private final WalletProperties wallet;
    private final AgentWalletProperties properties;

    AgentWalletDeliveryJob(AgentWalletService allocations, WalletProperties wallet, AgentWalletProperties properties) {
        this.allocations = allocations;
        this.wallet = wallet;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${franchise.agent-wallet.interval-ms:5000}", initialDelayString = "${franchise.agent-wallet.interval-ms:5000}")
    void deliver() {
        if (!wallet.enabled()) {
            return;
        }
        try {
            int credited = allocations.deliverDue(properties.batchSize(), Duration.ofSeconds(properties.leaseSeconds()));
            if (credited > 0) {
                log.info("franchise.agent-wallet.credited count={}", credited);
            }
        } catch (RuntimeException e) {
            // The next run tries again; a claimed row is released when its lease runs out.
            log.warn("franchise.agent-wallet.run-failed reason={}", e.getMessage());
        }
    }
}
