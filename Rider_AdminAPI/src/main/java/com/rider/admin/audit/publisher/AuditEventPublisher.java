package com.rider.admin.audit.publisher;

import static com.rider.admin.audit.outbox.AuditOutboxConstants.*;
import static com.rider.admin.audit.publisher.AuditPublishConstants.*;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.rider.admin.audit.outbox.AuditOutboxEntry;
import com.rider.admin.audit.outbox.AuditOutboxProperties;
import com.rider.admin.audit.outbox.AuditOutboxRepository;
import com.rider.admin.integration.resilience.DownstreamDefaults;
import com.rider.admin.integration.resilience.ResilientCallers;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Durable publisher of domain audit events to Rider_AuditService (admin actions are must-not-lose).
 *
 * <p>{@link #publish} writes the already-redacted event to the outbox (Mongo or Postgres, per persistence mode) and
 * never throws, so a broken outbox cannot fail an admin action. {@link #flush} runs on a schedule: the instance that
 * holds the DB lease sends due rows in batches through the resilient client (the ingest is idempotent on eventId, so
 * a repeated send is harmless) and deletes them only after a 2xx. A failed batch stays, with exponential backoff per
 * row. The outbox is bounded: when {@code maxRows} is reached new events are refused with an ERROR log and a metric,
 * and rows older than the retention are removed the same way - nothing is dropped silently.
 */
@Slf4j
@Component
public class AuditEventPublisher {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final TypeReference<Map<String, Object>> EVENT_TYPE = new TypeReference<>() { };

    private final WebClient client;
    private final ResilientCaller caller;
    private final AuditOutboxRepository outbox;
    private final AuditOutboxProperties props;
    private final Clock clock;
    private final ObjectProvider<MeterRegistry> meters;
    private final String instanceId = UUID.randomUUID().toString();
    private volatile Instant lastRetentionSweep = Instant.EPOCH;

    @Autowired
    public AuditEventPublisher(@Qualifier("auditServiceWebClient") WebClient client, ResilientCallers callers,
                               AuditOutboxRepository outbox, AuditOutboxProperties props, Clock clock,
                               ObjectProvider<MeterRegistry> meters) {
        this(client, callers.get(DownstreamDefaults.AUDIT), outbox, props, clock, meters);
    }

    AuditEventPublisher(WebClient client, ResilientCaller caller, AuditOutboxRepository outbox,
                        AuditOutboxProperties props, Clock clock, ObjectProvider<MeterRegistry> meters) {
        this.client = client;
        this.caller = caller;
        this.outbox = outbox;
        this.props = props;
        this.clock = clock;
        this.meters = meters;
    }

    /**
     * Stores the event for delivery. Never blocks on the audit service and never throws.
     *
     * @return false when the event could not be stored (null, outbox full, or the store failed - each logged at ERROR)
     */
    public boolean publish(Map<String, Object> event) {
        if (event == null) return false;
        Object eventId = event.get("eventId");
        try {
            if (outbox.count() >= props.maxRows()) {
                count(OVERFLOW_METRIC);
                log.error("Audit outbox full ({} rows); refused event {}. Audit delivery is stuck or too slow",
                        props.maxRows(), eventId);
                return false;
            }
            Instant now = clock.instant();
            AuditOutboxEntry entry = new AuditOutboxEntry();
            entry.setId(String.valueOf(eventId));
            Object tenant = event.get("tenantId");
            entry.setTenantId(tenant == null ? null : String.valueOf(tenant));
            entry.setPayloadJson(JSON.writeValueAsString(event));
            entry.setCreatedAt(now);
            entry.setNextAttemptAt(now);
            outbox.save(entry);
            return true;
        } catch (JsonProcessingException | RuntimeException e) {
            count(ENQUEUE_FAILED_METRIC);
            log.error("Could not store audit event {} in the outbox: {}", eventId, e.getClass().getSimpleName());
            return false;
        }
    }

    /** Events waiting to be delivered. */
    public long pending() {
        return outbox.count();
    }

    /**
     * Drains due outbox rows. Safe on several instances: only the holder of the DB lease runs, and a repeated send
     * is harmless because the ingest is idempotent on eventId. Never throws.
     */
    @Scheduled(fixedDelayString = "${rider.admin.audit.publish-interval-ms:2000}")
    public void flush() {
        Instant now = clock.instant();
        boolean leased = false;
        try {
            leased = outbox.tryAcquireLease(instanceId, now, now.plus(props.leaseDuration()));
            if (!leased) return;
            sweepRetention(now);
            for (int i = 0; i < props.maxBatchesPerRun(); i++) {
                List<AuditOutboxEntry> due = outbox.findDue(clock.instant(), props.batchSize());
                if (due.isEmpty() || !deliver(due)) break;
                if (due.size() < props.batchSize()) break;
            }
        } catch (RuntimeException e) {
            log.error("Audit outbox drain failed: {}", e.getClass().getSimpleName());
        } finally {
            if (leased) release();
        }
    }

    /** @return true when the batch was acknowledged and removed, false when it stays for a later attempt */
    private boolean deliver(List<AuditOutboxEntry> batch) {
        List<Map<String, Object>> events = new ArrayList<>(batch.size());
        List<String> unreadable = new ArrayList<>();
        for (AuditOutboxEntry e : batch) {
            try {
                events.add(JSON.readValue(e.getPayloadJson(), EVENT_TYPE));
            } catch (JsonProcessingException | RuntimeException ex) {
                unreadable.add(e.getId());
                log.error("Audit outbox row {} is unreadable and was removed", e.getId());
                count(EXPIRED_METRIC);
            }
        }
        outbox.deleteByIds(unreadable);
        if (events.isEmpty()) return true;
        try {
            caller.callBlocking(() -> client.post().uri(INGEST_PATH).contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(Map.of("events", events)).retrieve().toBodilessEntity(), Idempotency.SAFE);
        } catch (RuntimeException e) {
            count(DELIVERY_FAILED_METRIC);
            log.warn("Audit delivery failed; {} event(s) stay in the outbox: {}", events.size(), e.getClass().getSimpleName());
            reschedule(batch, unreadable, e);
            return false;
        }
        outbox.deleteByIds(batch.stream().map(AuditOutboxEntry::getId).filter(id -> !unreadable.contains(id)).toList());
        meter(DELIVERED_METRIC, events.size());
        return true;
    }

    private void reschedule(List<AuditOutboxEntry> batch, List<String> skip, RuntimeException cause) {
        Instant now = clock.instant();
        String reason = cause.getClass().getSimpleName();
        for (AuditOutboxEntry e : batch) {
            if (skip.contains(e.getId())) continue;
            e.setAttempts(e.getAttempts() + 1);
            e.setLastError(reason.length() > MAX_ERROR_LENGTH ? reason.substring(0, MAX_ERROR_LENGTH) : reason);
            e.setNextAttemptAt(now.plus(backoff(e.getAttempts())));
            try {
                outbox.save(e);
            } catch (RuntimeException ex) {
                log.error("Could not record the retry of audit event {}: {}", e.getId(), ex.getClass().getSimpleName());
            }
        }
    }

    /** base * 2^(attempt-1), capped. */
    Duration backoff(int attempts) {
        long factor = 1L << Math.min(Math.max(attempts - 1, 0), 30);
        Duration d = props.backoffBase().multipliedBy(factor);
        return d.compareTo(props.backoffMax()) > 0 ? props.backoffMax() : d;
    }

    private void sweepRetention(Instant now) {
        if (now.isBefore(lastRetentionSweep.plusSeconds(RETENTION_SWEEP_SECONDS))) return;
        lastRetentionSweep = now;
        long removed = outbox.deleteCreatedBefore(now.minus(props.retention()));
        if (removed > 0) {
            meter(EXPIRED_METRIC, removed);
            log.error("Removed {} audit event(s) that stayed undelivered longer than {}", removed, props.retention());
        }
    }

    private void release() {
        try {
            outbox.releaseLease(instanceId);
        } catch (RuntimeException e) {
            log.warn("Could not release the audit outbox lease (it expires on its own): {}", e.getClass().getSimpleName());
        }
    }

    private void count(String metric) {
        meter(metric, 1);
    }

    private void meter(String metric, double amount) {
        try {
            MeterRegistry registry = meters.getIfAvailable();
            if (registry != null) registry.counter(metric).increment(amount);
        } catch (RuntimeException ignored) {
            // metrics must never affect audit delivery
        }
    }
}
