package com.railcab.train.booking.repository;

/**
 * Aggregates for the performance report summary.
 *
 * @param total     bookings in the window
 * @param confirmed confirmed bookings
 * @param cancelled cancelled or partially cancelled bookings
 * @param refunded  cancelled bookings whose payment is refunded
 */
public record PerformanceStats(long total, long confirmed, long cancelled, long refunded) {
}
