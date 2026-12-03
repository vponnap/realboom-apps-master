package com.railcab.wallet.domain.model;

import java.time.Instant;

/**
 * PENDING sales of one organization and app posted before a moment (the stale-settlement report).
 *
 * @param tenantId organization
 * @param appCode  app
 * @param count    how many sales
 * @param total    their gross (journal totals)
 * @param oldest   when the oldest one was posted
 */
public record PendingSalesSummary(String tenantId, String appCode, long count, Money total, Instant oldest) {
}
