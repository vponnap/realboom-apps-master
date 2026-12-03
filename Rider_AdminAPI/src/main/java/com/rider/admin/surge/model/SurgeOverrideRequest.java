package com.rider.admin.surge.model;

import com.rider.admin.surge.SurgeConstants;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;

/**
 * Body of {@code POST /api/v1/admin/surge/zones/{zoneId}/override}.
 *
 * @param multiplier surge multiplier, 1.0..10.0
 * @param expiresAt  ISO-8601 instant when the surge ends (must be in the future); null = until removed
 */
public record SurgeOverrideRequest(
        @NotNull @DecimalMin(SurgeConstants.MIN_MULTIPLIER) @DecimalMax(SurgeConstants.MAX_MULTIPLIER) Double multiplier,
        Instant expiresAt) {
}
