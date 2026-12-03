package com.railcab.config.outbox;

/**
 * Port to the event bus (none today: see {@link OutboxOnlyConfigEventPublisher}). Implementations throw when the event
 * could not be delivered.
 */
public interface ConfigEventPublisher {

    /**
     * Publishes a JSON message.
     *
     * @param channel channel name, e.g. {@code rider:config:changed}
     * @param json    the message body
     * @throws RuntimeException when it could not be sent (the caller keeps the event and retries later)
     */
    void publish(String channel, String json);
}
