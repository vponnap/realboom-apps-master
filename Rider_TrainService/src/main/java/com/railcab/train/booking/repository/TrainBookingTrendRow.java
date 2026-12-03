package com.railcab.train.booking.repository;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Raw row behind the dashboard booking-trend chart; the caller buckets rows by day so the query
 * stays database-portable.
 *
 * @param createdAt   when the booking was created
 * @param totalAmount the booking total (may be null)
 */
public record TrainBookingTrendRow(OffsetDateTime createdAt, BigDecimal totalAmount) {
}
