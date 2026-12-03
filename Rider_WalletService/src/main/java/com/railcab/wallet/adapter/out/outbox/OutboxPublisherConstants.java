package com.railcab.wallet.adapter.out.outbox;

import java.time.Duration;

/** Fixed values of the Kafka event publisher. */
final class OutboxPublisherConstants {

    private OutboxPublisherConstants() {
    }

    /** Bounded wait for the broker acknowledgement, so the relay knows whether to mark the outbox row sent. */
    static final Duration SEND_TIMEOUT = Duration.ofSeconds(10);
}
