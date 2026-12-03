package com.railcab.train.booking.repository;

import java.time.OffsetDateTime;

/**
 * Raw row behind the performance report time series; the caller buckets by day/month.
 *
 * @param createdAt          when the booking was created
 * @param irctcBookingStatus IRCTC booking status code
 * @param localPaymentStatus local payment status code
 */
public record PerformanceTimeRow(OffsetDateTime createdAt, String irctcBookingStatus, String localPaymentStatus) {
}
