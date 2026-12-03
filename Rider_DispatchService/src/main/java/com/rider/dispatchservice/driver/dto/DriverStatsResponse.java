package com.rider.dispatchservice.driver.dto;

import java.util.Map;

/**
 * Driver counts for {@code GET /api/v1/internal/admin/drivers/stats} (Rider_AdminAPI dashboards).
 *
 * @param total          every driver
 * @param byStatus       drivers per status code (statuses with no driver are absent)
 * @param online         drivers currently online
 * @param createdBetween drivers created inside the requested window (all drivers when no window was given)
 */
public record DriverStatsResponse(long total, Map<String, Long> byStatus, long online, long createdBetween) {}
