package com.rider.pricingservice.dto;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Body of {@code PUT /api/v1/internal/pricing/geo-zones/{id}/surge-override} (called by Rider_AdminAPI).
 *
 * @param multiplier surge multiplier, 1.0..10.0
 * @param expiresAt  when the surge stops applying (must be in the future); null = until cleared
 * @param setBy      admin that set it (at most 64 characters), optional
 */
public record ZoneSurgeOverrideRequest(BigDecimal multiplier, Instant expiresAt, String setBy) {
}
