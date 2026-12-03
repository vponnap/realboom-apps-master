package com.rider.dispatchservice.driver.dto;

import java.util.List;

/** One page of drivers for {@code GET /api/v1/internal/admin/drivers/page} (Rider_AdminAPI). */
public record DriverPageResponse(List<DriverResponse> content, long totalElements) {}
