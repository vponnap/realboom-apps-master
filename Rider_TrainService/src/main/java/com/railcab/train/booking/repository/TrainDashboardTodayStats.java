package com.railcab.train.booking.repository;

import java.math.BigDecimal;

/**
 * Aggregates for the admin dashboard "today" tiles.
 *
 * @param total     bookings created in the window
 * @param revenue   sum of booking totals
 * @param confirmed bookings in a confirmed status
 * @param failed    bookings in a failed status
 * @param pending   bookings neither confirmed, failed nor cancelled
 */
public record TrainDashboardTodayStats(long total, BigDecimal revenue, long confirmed, long failed, long pending) {
}
