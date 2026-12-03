package com.railcab.train.booking.repository;

import java.time.OffsetDateTime;

/**
 * Raw row behind the TDR report time series (cancelled bookings); the caller buckets by day/month.
 *
 * @param createdAt          when the booking was created
 * @param localPaymentStatus the booking's local payment status
 */
public record TdrTimeRow(OffsetDateTime createdAt, String localPaymentStatus) {
}
