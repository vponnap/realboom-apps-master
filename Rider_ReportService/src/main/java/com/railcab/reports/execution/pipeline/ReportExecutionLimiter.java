package com.railcab.reports.execution.pipeline;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;

/**
 * Provides concurrency limiting for report execution.
 */
@Component
public class ReportExecutionLimiter {

    @Value("${report.execution.max-concurrency:20}")
    private int maxConcurrency;

    @Value("${report.execution.per-key-max-concurrency:1}")
    private int perKeyMaxConcurrency;

    @Value("${report.execution.acquire-timeout-ms:200}")
    private long acquireTimeoutMs;

    private Semaphore globalSemaphore;
    private final ConcurrentHashMap<String, Semaphore> keySemaphores = new ConcurrentHashMap<>();

    /**
     * Initializes the semaphore with configured concurrency.
     */
    @PostConstruct
    void init() {
        globalSemaphore = new Semaphore(maxConcurrency, true);
    }

    /**
     * Attempts to acquire both global and per-key permits within timeout.
     */
    public boolean tryAcquire(String productName, String reportCode) throws InterruptedException {
        if (!globalSemaphore.tryAcquire(acquireTimeoutMs, TimeUnit.MILLISECONDS)) {
            return false;
        }
        String key = key(productName, reportCode);
        Semaphore keySemaphore = keySemaphores.computeIfAbsent(key, k -> new Semaphore(perKeyMaxConcurrency, true));
        if (!keySemaphore.tryAcquire(acquireTimeoutMs, TimeUnit.MILLISECONDS)) {
            globalSemaphore.release();
            return false;
        }
        return true;
    }

    /**
     * Releases a concurrency permit.
     */
    public void release(String productName, String reportCode) {
        String key = key(productName, reportCode);
        Semaphore keySemaphore = keySemaphores.get(key);
        if (keySemaphore != null) {
            keySemaphore.release();
        }
        globalSemaphore.release();
    }

    public int availableGlobalPermits() {
        return globalSemaphore.availablePermits();
    }

    private String key(String productName, String reportCode) {
        return (productName == null ? "NA" : productName) + "::" + (reportCode == null ? "NA" : reportCode);
    }
}
