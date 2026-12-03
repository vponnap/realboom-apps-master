package com.railcab.searchsync.adapter.out.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import org.junit.jupiter.api.Test;

/** Metric names are searchsync.&lt;area&gt;.&lt;name&gt; and tags are only job, model and result. */
class MicrometerSyncMetricsTest {

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final MicrometerSyncMetrics metrics = new MicrometerSyncMetrics(registry);

    @Test
    void countersUseTheDocumentedNamesAndLowCardinalityTags() {
        metrics.recordsRead("j", "USER", 5);
        metrics.recordsTransformed("j", "USER", 4);
        metrics.recordsWritten("j", "USER", 3);
        metrics.recordsRejected("j", "USER", 1);
        metrics.recordsSkipped("j", "USER", 1);
        metrics.recordsWithoutOwner("j", "USER", 2);
        metrics.bulkRetried("j", "USER", 7);
        metrics.reconcileStale("j", "USER", 9);
        metrics.reconcileDeleted("j", "USER", 8);
        assertThat(registry.get("searchsync.records.read").tags("job", "j", "model", "USER").counter().count()).isEqualTo(5);
        assertThat(registry.get("searchsync.records.transformed").counter().count()).isEqualTo(4);
        assertThat(registry.get("searchsync.records.written").counter().count()).isEqualTo(3);
        assertThat(registry.get("searchsync.records.rejected").counter().count()).isEqualTo(1);
        assertThat(registry.get("searchsync.records.skipped").counter().count()).isEqualTo(1);
        assertThat(registry.get("searchsync.records.without_owner").counter().count()).isEqualTo(2);
        assertThat(registry.get("searchsync.bulk.retried").counter().count()).isEqualTo(7);
        assertThat(registry.get("searchsync.reconcile.stale").counter().count()).isEqualTo(9);
        assertThat(registry.get("searchsync.reconcile.deleted").counter().count()).isEqualTo(8);
        registry.getMeters().forEach(meter -> assertThat(meter.getId().getName()).startsWith("searchsync."));
        registry.getMeters().forEach(meter -> assertThat(meter.getId().getTags().stream().map(t -> t.getKey()))
                .isSubsetOf("job", "model", "result"));
    }

    @Test
    void bulkLatencyRunDurationAndWatermarkLag() {
        metrics.bulkSent("j", "USER", Duration.ofMillis(120), 2048);
        metrics.watermarkLag("j", "USER", Duration.ofMinutes(3));
        metrics.watermarkLag("j", "USER", Duration.ofMinutes(5));
        metrics.runFinished("j", "USER", "success", Duration.ofSeconds(9));
        assertThat(registry.get("searchsync.bulk.latency").timer().totalTime(java.util.concurrent.TimeUnit.MILLISECONDS)).isEqualTo(120);
        assertThat(registry.get("searchsync.bulk.bytes").summary().totalAmount()).isEqualTo(2048);
        assertThat(registry.get("searchsync.watermark.lag").gauge().value()).isEqualTo(300);
        assertThat(registry.get("searchsync.run.duration").tags("result", "success").timer().count()).isEqualTo(1);
        assertThat(registry.get("searchsync.run.result").tags("result", "success").counter().count()).isEqualTo(1);
    }

    @Test
    void zeroCountsCreateNoMeters() {
        metrics.recordsRejected("j", "USER", 0);
        assertThat(registry.getMeters()).isEmpty();
    }
}
