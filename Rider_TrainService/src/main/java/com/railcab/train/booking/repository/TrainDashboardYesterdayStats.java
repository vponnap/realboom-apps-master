package com.railcab.train.booking.repository;

import java.math.BigDecimal;

/**
 * Aggregates for the admin dashboard "yesterday" comparison.
 *
 * @param total     bookings created in the window
 * @param revenue   sum of booking totals
 * @param confirmed bookings in a confirmed status
 */
public record TrainDashboardYesterdayStats(long total, BigDecimal revenue, long confirmed) {
}
