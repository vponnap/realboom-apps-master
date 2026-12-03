package com.railcab.wallet.application;

import com.railcab.wallet.domain.port.EventPublisher;
import com.railcab.wallet.domain.port.OutboxRepository;
import com.railcab.wallet.domain.port.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;

/**
 * Relays PENDING outbox events to the event bus in creation order, one batch per round, on one instance at a time.
 * A failed delivery is retried next round until {@code outboxMaxAttempts}, then marked FAILED. Consumers (NMS,
 * analytics) must be idempotent on the event's journal/target id: an event may be delivered more than once.
 */
@Service
public class OutboxRelayService {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelayService.class);

    private final OutboxRepository outbox;
    private final EventPublisher publisher;
    private final SchedulerLock lock;
    private final WalletSettings settings;
    private final Clock clock;

    public OutboxRelayService(OutboxRepository outbox, EventPublisher publisher, SchedulerLock lock,
                              WalletSettings settings, Clock clock) {
        this.outbox = outbox;
        this.publisher = publisher;
        this.lock = lock;
        this.settings = settings;
        this.clock = clock;
    }

    /** @return events delivered this round (0 when another instance holds the lease) */
    public int relayScheduled() {
        if (!lock.tryAcquire(WalletApplicationConstants.LOCK_OUTBOX_RELAY, settings.schedulerLease().toMillis())) {
            return 0;
        }
        try {
            return relayBatch();
        } finally {
            lock.release(WalletApplicationConstants.LOCK_OUTBOX_RELAY);
        }
    }

    /** Delivers one batch. */
    public int relayBatch() {
        int sent = 0;
        for (OutboxRepository.Pending pending : outbox.fetchPending(settings.outboxBatchSize())) {
            var event = pending.event();
            try {
                publisher.publish(event.eventType(), event.messageKey(), event.payload());
                outbox.markSent(event.id(), clock.instant());
                sent++;
            } catch (RuntimeException e) {
                int attempts = pending.attempts() + 1;
                boolean giveUp = attempts >= settings.outboxMaxAttempts();
                String reason = e.getClass().getSimpleName();
                outbox.markFailed(event.id(), attempts, reason.length() > WalletApplicationConstants.MAX_OUTBOX_ERROR_LENGTH
                        ? reason.substring(0, WalletApplicationConstants.MAX_OUTBOX_ERROR_LENGTH) : reason, giveUp);
                log.warn("wallet.outbox.publish-failed event={} type={} attempts={} giveUp={} reason={}",
                        event.id(), event.eventType(), attempts, giveUp, reason);
            }
        }
        return sent;
    }
}
