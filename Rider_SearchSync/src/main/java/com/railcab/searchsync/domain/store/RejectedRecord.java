package com.railcab.searchsync.domain.store;

import java.time.Instant;

/**
 * A record that did not make it into the index.
 *
 * @param runId  the run
 * @param job    the job
 * @param model  the model
 * @param key    the source key or document id (null when unknown)
 * @param stage  where it was rejected (see {@link RejectionStage})
 * @param reason why
 * @param at     when
 */
public record RejectedRecord(String runId, String job, String model, String key, String stage, String reason,
                             Instant at) {
}
