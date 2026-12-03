package com.railcab.reports.observability;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.MemoryUsage;
import java.lang.management.ThreadMXBean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;

@Component
@Slf4j
public class JvmAndRedisGauges {

    private final MemoryMXBean memoryMXBean = ManagementFactory.getMemoryMXBean();
    private final ThreadMXBean threadMXBean = ManagementFactory.getThreadMXBean();
    private final RedisConnectionFactory redisConnectionFactory;

    private final AtomicInteger redisUp = new AtomicInteger(0);
    private final AtomicLong redisPingMs = new AtomicLong(-1L);

    public JvmAndRedisGauges(MeterRegistry meterRegistry, RedisConnectionFactory redisConnectionFactory) {
        this.redisConnectionFactory = redisConnectionFactory;

        meterRegistry.gauge("reports.jvm.heap.usage.ratio", this, JvmAndRedisGauges::heapUsageRatio);
        meterRegistry.gauge("reports.jvm.threads.live", this, JvmAndRedisGauges::liveThreads);
        meterRegistry.gauge("reports.redis.up", redisUp);
        meterRegistry.gauge("reports.redis.ping.ms", redisPingMs);
    }

    @Scheduled(initialDelayString = "${app.metrics.redis.ping.initial-delay-ms:5000}", fixedDelayString = "${app.metrics.redis.ping-interval-ms:30000}")
    public void refreshRedisHealthGauge() {
        long start = System.nanoTime();
        try (RedisConnection connection = redisConnectionFactory.getConnection()) {
            String ping = connection.ping();
            long tookMs = (System.nanoTime() - start) / 1_000_000;
            redisUp.set("PONG".equalsIgnoreCase(ping) ? 1 : 0);
            redisPingMs.set(tookMs);
        } catch (Exception ex) {
            redisUp.set(0);
            redisPingMs.set(-1L);
            log.debug("Redis ping gauge update failed: {}", ex.getMessage());
        }
    }

    private double heapUsageRatio() {
        MemoryUsage heap = memoryMXBean.getHeapMemoryUsage();
        long max = heap.getMax();
        if (max <= 0) {
            return 0.0;
        }
        return (double) heap.getUsed() / (double) max;
    }

    private double liveThreads() {
        return threadMXBean.getThreadCount();
    }
}
