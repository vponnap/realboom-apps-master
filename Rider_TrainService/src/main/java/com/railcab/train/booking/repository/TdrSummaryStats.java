package com.railcab.train.booking.repository;

import java.math.BigDecimal;

/**
 * Aggregates for the TDR report summary (cancelled and partially cancelled bookings).
 *
 * @param totalCancelled   cancelled bookings in the window
 * @param refundProcessed  of those, refunded
 * @param pendingRefund    of those, not yet refunded
 * @param totalRefundValue sum of booking totals of the cancelled bookings
 */
public record TdrSummaryStats(long totalCancelled, long refundProcessed, long pendingRefund, BigDecimal totalRefundValue) {
}
