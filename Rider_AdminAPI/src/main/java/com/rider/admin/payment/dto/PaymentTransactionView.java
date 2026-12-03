package com.rider.admin.payment.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import com.rider.admin.shared.money.Money;

/**
 * A Rider_PaymentService payment as the admin UI shows it. Field names follow the AdminWeb's
 * PaymentTransaction model; {@code status} is the real PaymentStatus (INITIATED, AUTHORIZED,
 * CAPTURED, SETTLED, FAILED, CANCELLED, EXPIRED, REVERSED, REFUNDED, PARTIALLY_REFUNDED).
 * Fields the payment service does not hold (customer name/mobile, RRN, ...) are simply absent.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PaymentTransactionView(
        String id,
        String paymentId,
        String gateway,
        String invoiceNumber,
        String receiptNumber,
        String transactionId,
        String providerOrderId,
        /** The payment amount {code, value} (money stage 3: the currency is inside; transactionCurrency is gone). */
        Money transactionAmount,
        String status,
        String paymentMode,
        String rideId,
        String userId,
        String customerName,
        String mobile,
        String email,
        String driverId,
        String errorMessage,
        /** Set only for REFUNDED / PARTIALLY_REFUNDED payments (mirrors status). */
        String refundStatus,
        String createdAt,
        String updatedAt,
        String settledAt
) {
}
