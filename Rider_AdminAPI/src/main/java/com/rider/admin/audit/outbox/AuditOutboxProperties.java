package com.rider.admin.audit.outbox;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Tuning of the audit outbox ({@code rider.admin.audit.outbox.*}).
 *
 * @param maxRows          hard cap on waiting rows; beyond it new events are refused with an ERROR log and a metric
 * @param retention        rows older than this are removed (ERROR log + metric) so an unreachable audit service
 *                         cannot grow the store forever
 * @param batchSize        events per ingest call (the ingest accepts 1-500)
 * @param maxBatchesPerRun upper bound on batches sent in one scheduled run
 * @param backoffBase      delay after the first failed attempt; doubles per attempt
 * @param backoffMax       cap for the retry delay
 * @param leaseDuration    how long one instance owns the drain; must exceed the longest run
 */
@ConfigurationProperties(prefix = AuditOutboxConstants.PROPERTY_PREFIX)
public record AuditOutboxProperties(Integer maxRows, Duration retention, Integer batchSize, Integer maxBatchesPerRun,
                                    Duration backoffBase, Duration backoffMax, Duration leaseDuration) {

    public AuditOutboxProperties {
        maxRows = maxRows == null || maxRows <= 0 ? 100_000 : maxRows;
        retention = positive(retention, Duration.ofDays(30));
        batchSize = batchSize == null || batchSize <= 0 ? 100 : Math.min(batchSize, 500);
        maxBatchesPerRun = maxBatchesPerRun == null || maxBatchesPerRun <= 0 ? 20 : maxBatchesPerRun;
        backoffBase = positive(backoffBase, Duration.ofSeconds(5));
        backoffMax = positive(backoffMax, Duration.ofMinutes(15));
        leaseDuration = positive(leaseDuration, Duration.ofSeconds(60));
    }

    /** All defaults. */
    public static AuditOutboxProperties defaults() {
        return new AuditOutboxProperties(null, null, null, null, null, null, null);
    }

    private static Duration positive(Duration value, Duration fallback) {
        return value == null || value.isNegative() || value.isZero() ? fallback : value;
    }
}
