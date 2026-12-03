package com.railcab.train.booking.repository;

/**
 * Unfiltered per-status booking count (admin tab badges).
 *
 * @param irctcBookingStatus IRCTC booking status code as stored
 * @param count              number of bookings in that status
 */
public record TrainBookingStatusCountRow(String irctcBookingStatus, long count) {
}
