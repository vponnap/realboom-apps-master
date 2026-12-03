package com.railcab.franchise.adapter.out.audit;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.util.StringUtils;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import io.micrometer.core.instrument.MeterRegistry;

/**
 * Durable publisher of domain audit events. {@link #publish} writes the event to the outbox and never throws, so an audit problem
 * cannot fail a request; {@link #flush} claims due rows under a lease (safe with several instances), pushes them in batches and
 * removes them only after the audit service accepted them. A failed push keeps the rows and retries them with exponential backoff.
 * The table is bounded by {@code maxRows}: over it, only rows older than the retention are dropped, with an ERROR log and a metric.
 */
class AuditPublisher {

    private static final Logger log = LoggerFactory.getLogger(AuditPublisher.class);
    /** Batches sent in one run, so one run cannot hold the scheduler thread for long. */
    private static final int MAX_BATCHES_PER_RUN = 10;
    /** Doubling stops here; the configured maximum caps the delay afterwards. */
    private static final int MAX_BACKOFF_DOUBLINGS = 20;
    private static final ObjectMapper MAPPER = new ObjectMapper().findAndRegisterModules()
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);

    private final AuditProperties properties;
    private final AuditOutbox outbox;
    private final AuditSink sink;
    private final Clock clock;
    private final MeterRegistry metrics;

    AuditPublisher(AuditProperties properties, AuditOutbox outbox, AuditSink sink, Clock clock, MeterRegistry metrics) {
        this.properties = properties;
        this.outbox = outbox;
        this.sink = sink;
        this.clock = clock;
        this.metrics = metrics;
    }

    /** Stores the event in the outbox; does nothing when publishing is disabled. Never throws. */
    void publish(AuditEvent event) {
        if (!properties.enabled() || event == null) {
            return;
        }
        try {
            outbox.add(event.eventId(), event.tenantId(), MAPPER.writeValueAsString(event), clock.instant());
        } catch (JsonProcessingException | RuntimeException e) {
            metrics.counter(AuditConstants.METRIC_INSERT_FAILED).increment();
            log.error("franchise.audit.outbox-insert-failed eventId={} reason={}", event.eventId(), e.toString());
        }
    }

    /** Drains due outbox rows in batches until none is due, a push fails, or the per-run limit is reached. */
    @Scheduled(fixedDelayString = "${franchise.audit.publish.interval-ms:2000}", initialDelayString = "${franchise.audit.publish.interval-ms:2000}")
    void flush() {
        if (!properties.enabled()) {
            return;
        }
        try {
            enforceBound();
            if (!StringUtils.hasText(properties.serviceToken())) {
                return;
            }
            drain();
        } catch (RuntimeException e) {
            log.warn("franchise.audit.drain-failed reason={}", e.toString());
        }
    }

    private void drain() {
        Duration lease = Duration.ofMillis(properties.leaseMs());
        for (int i = 0; i < MAX_BATCHES_PER_RUN; i++) {
            List<AuditOutbox.Entry> claimed = outbox.claim(properties.batchSize(), clock.instant(), lease);
            if (claimed.isEmpty()) {
                return;
            }
            List<AuditOutbox.Entry> sendable = new ArrayList<>(claimed.size());
            List<AuditEvent> events = new ArrayList<>(claimed.size());
            List<String> unreadable = new ArrayList<>();
            for (AuditOutbox.Entry entry : claimed) {
                try {
                    events.add(MAPPER.readValue(entry.payload(), AuditEvent.class));
                    sendable.add(entry);
                } catch (JsonProcessingException e) {
                    unreadable.add(entry.eventId());
                    log.error("franchise.audit.outbox-row-unreadable eventId={} tenantId={}", entry.eventId(), entry.tenantId());
                }
            }
            if (!unreadable.isEmpty()) {
                // a corrupt payload can never be delivered; removing it keeps it from blocking the queue
                metrics.counter(AuditConstants.METRIC_DROPPED, "reason", "unreadable").increment(unreadable.size());
                outbox.delete(unreadable);
            }
            if (!events.isEmpty() && !push(sendable, events)) {
                return;
            }
        }
    }

    private boolean push(List<AuditOutbox.Entry> entries, List<AuditEvent> events) {
        try {
            sink.send(events);
        } catch (RuntimeException e) {
            Instant now = clock.instant();
            for (AuditOutbox.Entry entry : entries) {
                int attempts = entry.attempts() + 1;
                outbox.reschedule(entry.eventId(), attempts, now.plus(backoff(attempts)));
            }
            metrics.counter(AuditConstants.METRIC_SEND_FAILED).increment();
            log.warn("franchise.audit.push-failed events={} reason={}", entries.size(), e.getMessage());
            return false;
        }
        outbox.delete(entries.stream().map(AuditOutbox.Entry::eventId).toList());
        return true;
    }

    private Duration backoff(int attempts) {
        long millis = properties.backoffInitialMs() << Math.min(attempts - 1, MAX_BACKOFF_DOUBLINGS);
        return Duration.ofMillis(Math.min(properties.backoffMaxMs(), Math.max(millis, properties.backoffInitialMs())));
    }

    /** Keeps the table within {@code maxRows} by dropping only rows past the retention; fresh rows are never dropped. */
    private void enforceBound() {
        long excess = outbox.count() - properties.maxRows();
        if (excess <= 0) {
            return;
        }
        Instant cutoff = clock.instant().minus(Duration.ofHours(properties.retentionHours()));
        int dropped = outbox.deleteOldest(cutoff, (int) Math.min(excess, Integer.MAX_VALUE));
        if (dropped > 0) {
            metrics.counter(AuditConstants.METRIC_DROPPED, "reason", "retention").increment(dropped);
        }
        metrics.counter(AuditConstants.METRIC_OVERFLOW).increment();
        log.error("franchise.audit.outbox-over-limit maxRows={} excess={} droppedExpired={} retentionHours={}", properties.maxRows(),
                excess, dropped, properties.retentionHours());
    }
}
