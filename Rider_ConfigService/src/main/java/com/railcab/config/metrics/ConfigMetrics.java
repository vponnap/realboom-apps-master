package com.railcab.config.metrics;

import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.MeterRegistry;

/** Micrometer counters for the change pipeline. Tags carry the key class (risk) and action, never a value. */
@Component
public class ConfigMetrics {

    private final MeterRegistry registry;

    public ConfigMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    /** A change took effect (or was activated). */
    public void applied(String risk, String action) {
        registry.counter(MetricsConstants.CHANGES_APPLIED, MetricsConstants.TAG_RISK, risk, MetricsConstants.TAG_ACTION, action).increment();
    }

    /** A change request was refused (validation, scope, no-op ...). */
    public void rejected(String reason) {
        registry.counter(MetricsConstants.CHANGES_REJECTED, MetricsConstants.TAG_REASON, reason).increment();
    }

    /** An approved change was not applied because the stored value moved on. */
    public void stale() {
        registry.counter(MetricsConstants.CHANGES_STALE).increment();
    }

    /** A HIGH change was sent to maker-checker. */
    public void submittedForApproval() {
        registry.counter(MetricsConstants.CHANGES_SUBMITTED_FOR_APPROVAL).increment();
    }

    /** An outbox event reached Redis. */
    public void eventPublished() {
        registry.counter(MetricsConstants.EVENTS_PUBLISHED).increment();
    }

    /** An outbox event could not be published yet. */
    public void eventPublishFailed() {
        registry.counter(MetricsConstants.EVENTS_PUBLISH_FAILURES).increment();
    }
}
