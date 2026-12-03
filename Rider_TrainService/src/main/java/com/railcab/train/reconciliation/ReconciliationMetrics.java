package com.railcab.train.reconciliation;

import com.railcab.train.cancellation.PendingCancellationSettler;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicInteger;

import static com.railcab.train.reconciliation.ReconciliationConstants.*;

/** Micrometer counters of the reconciliation outcomes. */
@Component
public class ReconciliationMetrics {

    private final MeterRegistry registry;
    private final AtomicInteger unverifiedPayments = new AtomicInteger();

    /**
     * Creates the metrics and registers the unverified-payments gauge.
     *
     * @param registry the meter registry
     */
    public ReconciliationMetrics(MeterRegistry registry) {
        this.registry = registry;
        registry.gauge(METRIC_UNVERIFIED, unverifiedPayments);
    }

    /** Counts one booking outcome: success, failed, pending, manual_review or conflict. */
    public void outcome(String outcome) {
        registry.counter(METRIC_OUTCOME, "outcome", outcome).increment();
    }

    /** Counts one automatic refund attempt: triggered, failed or skipped. */
    public void autoRefund(String result) {
        registry.counter(METRIC_AUTO_REFUND, "result", result).increment();
    }

    /** Counts what a cancellation settlement pass did. */
    public void settle(PendingCancellationSettler.Summary s) {
        add("settled", s.settled());
        add("rejected", s.rejected());
        add("escalated", s.escalated());
    }

    /** Counts a run skipped because another instance holds the lease. */
    public void skippedRun() {
        registry.counter(METRIC_SKIPPED).increment();
    }

    /** Sets the number of payment orders never verified by the client. */
    public void unverifiedPayments(int count) {
        unverifiedPayments.set(count);
    }

    private void add(String result, int n) {
        if (n > 0) {
            registry.counter(METRIC_SETTLE, "result", result).increment(n);
        }
    }
}
