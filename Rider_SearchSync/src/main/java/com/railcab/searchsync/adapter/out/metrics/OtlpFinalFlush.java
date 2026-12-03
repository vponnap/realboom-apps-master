package com.railcab.searchsync.adapter.out.metrics;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.composite.CompositeMeterRegistry;
import io.micrometer.registry.otlp.OtlpMeterRegistry;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;

/**
 * Pushes the metrics of the run to the OTLP collector one last time when the application context closes.
 *
 * <p>Why it exists: a batch process lives for seconds or minutes and the registry pushes every {@code step} (15 s by
 * default), so without a final push the last interval, which holds most of a short job, is lost. Micrometer's
 * {@code OtlpMeterRegistry.close()} publishes a last interval only for DELTA aggregation; with the default CUMULATIVE
 * temporality (what the platform's other services and a Prometheus-backed collector expect) it does not publish at all, and
 * {@code publish()} is protected with no public flush. This bean calls it by reflection. It runs when the context closes,
 * before the registry bean is destroyed ({@code SpringApplication.exit} closes the context before the JVM stops), and every
 * HTTP call is bounded by {@code management.otlp.metrics.export.connect-timeout/read-timeout}, so an unreachable collector
 * delays the exit by seconds, never indefinitely. A failure is logged and never changes the exit code.
 * {@code StartupAndMetricsFlushTest} fails if a Micrometer upgrade breaks this.
 */
public final class OtlpFinalFlush implements DisposableBean {

    private static final Logger LOG = LoggerFactory.getLogger(OtlpFinalFlush.class);
    private static final String PUBLISH = "publish";

    private final MeterRegistry registry;

    public OtlpFinalFlush(MeterRegistry registry) {
        this.registry = registry;
    }

    @Override
    public void destroy() {
        for (OtlpMeterRegistry otlp : otlpRegistries(registry)) {
            try {
                Method publish = OtlpMeterRegistry.class.getDeclaredMethod(PUBLISH);
                publish.setAccessible(true);
                publish.invoke(otlp);
                LOG.info("final metrics pushed");
            } catch (ReflectiveOperationException | RuntimeException e) {
                LOG.warn("the final metrics push failed: {}", e.toString());
            }
        }
    }

    private static List<OtlpMeterRegistry> otlpRegistries(MeterRegistry registry) {
        List<OtlpMeterRegistry> found = new ArrayList<>();
        if (registry instanceof OtlpMeterRegistry otlp) {
            found.add(otlp);
        } else if (registry instanceof CompositeMeterRegistry composite) {
            composite.getRegistries().stream().filter(OtlpMeterRegistry.class::isInstance).map(OtlpMeterRegistry.class::cast)
                    .forEach(found::add);
        }
        return found;
    }
}
