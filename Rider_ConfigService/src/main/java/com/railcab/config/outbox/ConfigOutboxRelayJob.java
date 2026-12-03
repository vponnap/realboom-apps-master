package com.railcab.config.outbox;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Timer for {@link ConfigOutboxRelayService}; switch off with {@code railcab.config.outbox.relay-enabled=false}. */
@Component
@ConditionalOnProperty(name = "railcab.config.outbox.relay-enabled", havingValue = "true", matchIfMissing = true)
public class ConfigOutboxRelayJob {

    private final ConfigOutboxRelayService relay;

    public ConfigOutboxRelayJob(ConfigOutboxRelayService relay) {
        this.relay = relay;
    }

    @Scheduled(initialDelayString = "${railcab.config.outbox.relay-interval-ms:2000}",
            fixedDelayString = "${railcab.config.outbox.relay-interval-ms:2000}")
    public void run() {
        relay.relay();
    }
}
