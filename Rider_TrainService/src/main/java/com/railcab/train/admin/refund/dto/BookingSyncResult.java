package com.railcab.train.admin.refund.dto;

import com.railcab.train.admin.booking.dto.TrainBookingItem;

/**
 * Result of re-checking one booking.
 *
 * @param booking the booking after the check
 * @param message what the check found
 */
public record BookingSyncResult(TrainBookingItem booking, String message) {
}
