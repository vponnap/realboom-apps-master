package com.railcab.wallet.adapter.in.scheduler;

import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Settings of the one-time earnings-transfer job ({@code railcab.wallet.earnings-transfer.*}): moving drivers' unspent wallet-ride
 * earnings (RIDE_EARNING credits) into their payout balance before {@code DRIVER_EARNINGS_WALLET_PAYOUTS} is switched on
 * (docs/OPERATING_MODEL_DESIGN.md, section 6, part 4c).
 *
 * @param enabled    runs the job ({@code WALLET_EARNINGS_TRANSFER_ENABLED}); off by default
 * @param runId      the run's id ({@code WALLET_EARNINGS_TRANSFER_RUN_ID}); every driver is moved once per run id, so keep it fixed
 *                   for the one-time move (the internal endpoint called with the same id shares its keys); default {@code initial}
 * @param batchSize  drivers read per page (at most 100); default 100
 * @param intervalMs pause between passes while the job is on and not yet complete; default 10 minutes
 */
@Validated
@ConfigurationProperties(prefix = "railcab.wallet.earnings-transfer")
public record EarningsTransferJobProperties(boolean enabled, String runId, @Positive Integer batchSize, @Positive Long intervalMs) {

    /** Default run id of the one-time move. */
    public static final String DEFAULT_RUN_ID = "initial";
    /** Default page size. */
    public static final int DEFAULT_BATCH_SIZE = 100;
    /** Default pause between passes. */
    public static final long DEFAULT_INTERVAL_MS = 600_000L;

    /** Applies the defaults. */
    public EarningsTransferJobProperties {
        runId = runId == null || runId.isBlank() ? DEFAULT_RUN_ID : runId.trim();
        batchSize = batchSize == null ? DEFAULT_BATCH_SIZE : batchSize;
        intervalMs = intervalMs == null ? DEFAULT_INTERVAL_MS : intervalMs;
    }
}
