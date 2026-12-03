package com.railcab.config.setting.dto;

import java.time.Instant;

/**
 * The stored value of a setting in one scope. {@code cityCode} is null for GLOBAL. {@code value} is null when only a
 * scheduled change exists.
 */
public record ValueView(String scopeType, String cityCode, String value, long version, String status,
                        Instant effectiveFrom, String setBy, String reason, PendingView pending) {
}
