package com.rider.dispatchservice.driver.dto;

import lombok.Builder;
import lombok.Value;

/** Per-driver ride-request event counts for {@code GET /api/v1/internal/admin/driver-events/summary}. */
@Value
@Builder
public class DriverEventSummaryResponse {
    String driverId;
    long offered;
    long accepted;
    long declined;
    long expired;
}
