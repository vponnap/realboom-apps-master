package com.railcab.config.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * The event bus used to be a Redis pub/sub channel ({@code rider:config:changed}), but no service or app in the
 * platform ever subscribed to it, so every publish was a round trip nobody read. Change events are now only recorded
 * in {@code config_outbox}, which the relay still drains in order; consumers learn about changes by polling
 * {@code /internal/changes?since=}. Restoring a real bus means providing another {@link ConfigEventPublisher}.
 */
@Component
public class OutboxOnlyConfigEventPublisher implements ConfigEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxOnlyConfigEventPublisher.class);

    @Override
    public void publish(String channel, String json) {
        log.debug("config.outbox.recorded channel={} bytes={}", channel, json == null ? 0 : json.length());
    }
}
