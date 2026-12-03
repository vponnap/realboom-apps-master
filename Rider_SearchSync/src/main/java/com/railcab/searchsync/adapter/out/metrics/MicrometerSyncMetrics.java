package com.railcab.searchsync.adapter.out.metrics;

import com.railcab.searchsync.domain.metrics.SyncMetrics;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/** Records run metrics on a Micrometer registry (OTLP in production). */
public final class MicrometerSyncMetrics implements SyncMetrics {

    private final MeterRegistry registry;
    private final Map<String, AtomicLong> lagSeconds = new ConcurrentHashMap<>();

    public MicrometerSyncMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    @Override
    public void recordsRead(String job, String model, long count) {
        count(MetricNames.RECORDS_READ, job, model, count);
    }

    @Override
    public void recordsTransformed(String job, String model, long count) {
        count(MetricNames.RECORDS_TRANSFORMED, job, model, count);
    }

    @Override
    public void recordsWritten(String job, String model, long count) {
        count(MetricNames.RECORDS_WRITTEN, job, model, count);
    }

    @Override
    public void recordsRejected(String job, String model, long count) {
        count(MetricNames.RECORDS_REJECTED, job, model, count);
    }

    @Override
    public void recordsSkipped(String job, String model, long count) {
        count(MetricNames.RECORDS_SKIPPED, job, model, count);
    }

    @Override
    public void recordsWithoutOwner(String job, String model, long count) {
        count(MetricNames.RECORDS_WITHOUT_OWNER, job, model, count);
    }

    @Override
    public void bulkRetried(String job, String model, long retriedItems) {
        count(MetricNames.BULK_RETRIED, job, model, retriedItems);
    }

    @Override
    public void bulkSent(String job, String model, Duration latency, long bytes) {
        Timer.builder(MetricNames.BULK_LATENCY).tags(tags(job, model)).register(registry).record(latency);
        DistributionSummary.builder(MetricNames.BULK_BYTES).baseUnit("bytes").tags(tags(job, model)).register(registry)
                .record(bytes);
    }

    @Override
    public void reconcileStale(String job, String model, long count) {
        count(MetricNames.RECONCILE_STALE, job, model, count);
    }

    @Override
    public void reconcileDeleted(String job, String model, long count) {
        count(MetricNames.RECONCILE_DELETED, job, model, count);
    }

    @Override
    public void watermarkLag(String job, String model, Duration lag) {
        AtomicLong holder = lagSeconds.computeIfAbsent(job + "|" + model, key -> {
            AtomicLong value = new AtomicLong();
            Gauge.builder(MetricNames.WATERMARK_LAG, value, AtomicLong::get).baseUnit("seconds").strongReference(true)
                    .tags(tags(job, model)).register(registry);
            return value;
        });
        holder.set(lag.toSeconds());
    }

    @Override
    public void runFinished(String job, String model, String result, Duration duration) {
        Tags withResult = tags(job, model).and(MetricNames.TAG_RESULT, result);
        Timer.builder(MetricNames.RUN_DURATION).tags(withResult).register(registry).record(duration);
        registry.counter(MetricNames.RUN_RESULT, withResult).increment();
    }

    private void count(String name, String job, String model, long amount) {
        if (amount > 0) {
            registry.counter(name, tags(job, model)).increment(amount);
        }
    }

    private static Tags tags(String job, String model) {
        return Tags.of(MetricNames.TAG_JOB, job, MetricNames.TAG_MODEL, model);
    }
}
