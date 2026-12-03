package com.railcab.config.setting.dto;

import java.time.Instant;

/**
 * Answer to a change request. {@code status} is APPLIED (200), SCHEDULED (200) or PENDING_APPROVAL (202, with
 * {@code changeRequestId}).
 */
public record ChangeOutcomeView(String status, Long version, String changeRequestId, Instant effectiveFrom) {
}
