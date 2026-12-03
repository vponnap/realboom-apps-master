package com.matrimonial.api.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings of the daily rollup behind the ops time-series analytics. Only used under the PostgreSQL backend; the other backends
 * always compute the analytics live.
 */
@Data
@ConfigurationProperties(prefix = "matrimony.analytics.rollup")
public class AnalyticsRollupProperties {

    /** Whether day-aligned time-series are served from stored daily numbers, and whether the rebuild job runs. */
    private boolean enabled = true;

    /** How many completed days (ending yesterday) are recomputed on every run, to pick up late changes. */
    private int recomputeDays = 2;

    /** How far back missing days are backfilled; never less than the widest range the analytics accept. */
    private int backfillDays = 366;

    /** Most days rebuilt in one transaction while backfilling. */
    private int chunkDays = 31;

    /** Pause between rebuild runs, in milliseconds. */
    private long intervalMs = 3_600_000;

    /** Delay before the first run after start-up, in milliseconds. */
    private long initialDelayMs = 30_000;
}
