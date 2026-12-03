package com.railcab.config.setting.dto;

import java.time.Instant;

/** A change waiting for its effective time. */
public record PendingView(String action, String value, Instant effectiveFrom, String reason, String maker,
                          String changeRequestId) {
}
