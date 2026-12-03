package com.railcab.franchise.adapter.in.scheduler;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.railcab.franchise.application.SaleOutboxRelayService;

/**
 * Books the paid sales kept in the outbox while Wallet was unreachable, every few seconds. Safe on several instances: each run
 * claims its rows under a database lease ({@code for update skip locked}), and Wallet books one journal per event id.
 */
@Component
class SaleOutboxRelayJob {

    private static final Logger log = LoggerFactory.getLogger(SaleOutboxRelayJob.class);

    private final SaleOutboxRelayService relay;

    SaleOutboxRelayJob(SaleOutboxRelayService relay) {
        this.relay = relay;
    }

    @Scheduled(fixedDelayString = "${franchise.sale-outbox.interval-ms:10000}", initialDelayString = "${franchise.sale-outbox.interval-ms:10000}")
    void relay() {
        try {
            relay.relayDue();
        } catch (RuntimeException e) {
            // The next run tries again; a claimed row is released when its lease runs out.
            log.warn("franchise.sale-outbox.run-failed reason={}", e.getMessage());
        }
    }
}
