package com.railcab.train.reconciliation.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Result of pausing or resuming the job on this instance.
 *
 * @param message what happened
 * @param running whether the job will run on its next tick
 */
@Schema(description = "Result of start/stop.")
public record ReconciliationToggleResponse(String message, boolean running) {
}
