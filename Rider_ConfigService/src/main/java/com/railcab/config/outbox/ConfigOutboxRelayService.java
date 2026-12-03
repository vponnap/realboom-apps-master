package com.railcab.config.outbox;

import java.time.Clock;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.railcab.config.config.ConfigServiceProperties;
import com.railcab.config.lock.SchedulerLock;
import com.railcab.config.metrics.ConfigMetrics;
import com.railcab.config.outbox.persistence.ConfigOutbox;
import com.railcab.config.outbox.repository.ConfigOutboxRepository;
import com.railcab.config.setting.SettingConstants;

/**
 * Publishes outbox events to the event bus in id order and marks them published. Under a {@link SchedulerLock}.
 * A bus failure never fails a change: the relay stops at the first failure, leaves that event (and the rest) in the
 * outbox and tries again on the next round, so events are delivered at least once and in order.
 */
@Service
public class ConfigOutboxRelayService {
    private static final Logger log = LoggerFactory.getLogger(ConfigOutboxRelayService.class);

    private final ConfigOutboxRepository outbox;
    private final ConfigEventPublisher publisher;
    private final SchedulerLock lock;
    private final ConfigServiceProperties properties;
    private final ConfigMetrics metrics;
    private final Clock clock;

    public ConfigOutboxRelayService(ConfigOutboxRepository outbox, ConfigEventPublisher publisher, SchedulerLock lock,
                                    ConfigServiceProperties properties, ConfigMetrics metrics, Clock clock) {
        this.outbox = outbox;
        this.publisher = publisher;
        this.lock = lock;
        this.properties = properties;
        this.metrics = metrics;
        this.clock = clock;
    }

    /**
     * Publishes the next batch.
     *
     * @return how many events were published
     */
    public int relay() {
        if (!lock.tryAcquire(SettingConstants.LOCK_OUTBOX, OutboxConstants.RELAY_LOCK_TTL_MS)) {
            return 0;
        }
        try {
            List<ConfigOutbox> batch = outbox.findUnpublished(properties.getOutbox().getBatchSize());
            int published = 0;
            for (ConfigOutbox event : batch) {
                try {
                    publisher.publish(properties.getOutbox().getChannel(), event.getPayload());
                } catch (RuntimeException e) {
                    metrics.eventPublishFailed();
                    log.warn("config.outbox.publish-failed eventId={} reason={}", event.getId(), e.getClass().getSimpleName());
                    break;
                }
                event.setPublishedAt(clock.instant());
                outbox.save(event);
                metrics.eventPublished();
                published++;
            }
            return published;
        } finally {
            lock.release(SettingConstants.LOCK_OUTBOX);
        }
    }
}
