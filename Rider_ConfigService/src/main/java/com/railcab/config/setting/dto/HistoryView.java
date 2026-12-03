package com.railcab.config.setting.dto;

import java.time.Instant;

/** One applied change. */
public record HistoryView(Long id, String key, String scopeType, String cityCode, long version, String oldValue,
                          String newValue, String action, String reason, String maker, String checker,
                          String changeRequestId, Instant effectiveFrom, Instant createdAt) {
}
