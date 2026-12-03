package com.railcab.train.reportjob;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Settings of the async report jobs ({@code railcab.train.report-jobs.*}).
 *
 * @param enabled             false switches the background sweep off (jobs are still accepted and run)
 * @param maxConcurrent       reports generated at the same time on one instance
 * @param maxActivePerUser    queued plus running jobs one user may have
 * @param retention           how long a finished result can be downloaded
 * @param purgeAfter          how long an expired job row stays listed before it is deleted
 * @param staleAfter          a RUNNING job not finished within this time is failed (its worker is gone)
 * @param queuedGrace         a QUEUED job older than this is picked up by the sweep (its submit-time dispatch was lost)
 * @param maintenanceInterval delay between sweeps
 * @param batchSize           jobs handled per sweep step
 * @param maxResultBytes      largest result stored; bigger reports fail
 */
@ConfigurationProperties(prefix = "railcab.train.report-jobs")
public record ReportJobProperties(Boolean enabled, Integer maxConcurrent, Integer maxActivePerUser, Duration retention,
                                  Duration purgeAfter, Duration staleAfter, Duration queuedGrace,
                                  Duration maintenanceInterval, Integer batchSize, Integer maxResultBytes) {

    /** Applies the defaults for settings that were not supplied. */
    public ReportJobProperties {
        enabled = enabled == null || enabled;
        maxConcurrent = maxConcurrent == null || maxConcurrent < 1 ? 2 : maxConcurrent;
        maxActivePerUser = maxActivePerUser == null || maxActivePerUser < 1 ? 5 : maxActivePerUser;
        retention = retention == null ? Duration.ofHours(24) : retention;
        purgeAfter = purgeAfter == null ? Duration.ofDays(7) : purgeAfter;
        staleAfter = staleAfter == null ? Duration.ofMinutes(15) : staleAfter;
        queuedGrace = queuedGrace == null ? Duration.ofSeconds(30) : queuedGrace;
        maintenanceInterval = maintenanceInterval == null ? Duration.ofSeconds(30) : maintenanceInterval;
        batchSize = batchSize == null || batchSize < 1 ? 50 : Math.min(batchSize, 500);
        maxResultBytes = maxResultBytes == null || maxResultBytes < 1 ? 10 * 1024 * 1024 : maxResultBytes;
    }
}
