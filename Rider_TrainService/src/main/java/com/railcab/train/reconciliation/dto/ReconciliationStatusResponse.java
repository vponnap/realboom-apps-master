package com.railcab.train.reconciliation.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * State of the reconciliation job on THIS instance.
 *
 * @param running         true when the job will run on its next tick (enabled and not paused)
 * @param enabled         the railcab.train.reconciliation.enabled setting
 * @param paused          the admin pause flag (per instance, lost on restart)
 * @param checkIntervalMs delay between runs
 * @param batchSize       bookings per run
 */
@Schema(description = "Reconciliation job state on this instance. The pause flag is per instance; the database lock "
        + "makes execution single-instance across the fleet.")
public record ReconciliationStatusResponse(boolean running, boolean enabled, boolean paused, long checkIntervalMs, int batchSize) {
}
