package com.railcab.wallet.domain.port;

import java.util.Map;

/** Delivers an outbox event to the event bus. */
public interface EventPublisher {

    /**
     * Publishes synchronously.
     *
     * @param topic   topic (the event type)
     * @param key     partition key, may be null
     * @param payload event body
     * @throws RuntimeException when the broker did not acknowledge the event
     */
    void publish(String topic, String key, Map<String, Object> payload);
}
