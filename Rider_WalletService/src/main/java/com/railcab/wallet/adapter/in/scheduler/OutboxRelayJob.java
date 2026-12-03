package com.railcab.wallet.adapter.in.scheduler;

import com.railcab.wallet.application.OutboxRelayService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Relays the outbox to Kafka on a fixed delay. Disabled with {@code railcab.wallet.outbox.relay-enabled=false}
 * (tests, or an environment without Kafka); events then stay PENDING and are relayed once it is switched on.
 */
@Component
@ConditionalOnProperty(prefix = "railcab.wallet.outbox", name = "relay-enabled", havingValue = "true", matchIfMissing = true)
public class OutboxRelayJob {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelayJob.class);

    private final OutboxRelayService relay;

    public OutboxRelayJob(OutboxRelayService relay) {
        this.relay = relay;
    }

    /** One relay round. */
    @Scheduled(initialDelayString = "${railcab.wallet.outbox.relay-interval-ms:5000}",
            fixedDelayString = "${railcab.wallet.outbox.relay-interval-ms:5000}")
    public void relay() {
        try {
            relay.relayScheduled();
        } catch (RuntimeException e) {
            log.error("wallet.job.outbox-relay.failed reason={}", e.getClass().getSimpleName(), e);
        }
    }
}
