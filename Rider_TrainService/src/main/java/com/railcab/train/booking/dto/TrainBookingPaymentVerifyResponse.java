package com.railcab.train.booking.dto;

/**
 * Result of payment verification.
 *
 * @param clientTransactionId the booking reference
 * @param paymentStatus       the booking's local payment status (PAID)
 */
public record TrainBookingPaymentVerifyResponse(String clientTransactionId, String paymentStatus) {
}
