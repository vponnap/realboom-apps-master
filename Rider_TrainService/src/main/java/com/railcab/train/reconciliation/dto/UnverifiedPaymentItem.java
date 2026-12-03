package com.railcab.train.reconciliation.dto;

import com.railcab.train.common.money.Money;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

/**
 * A Razorpay order created but never verified by the client. There is no gateway call to look the payment up
 * by order, so operations must check it in the Razorpay dashboard.
 *
 * @param bookingId       booking id
 * @param clientTxnId     booking reference
 * @param razorpayOrderId the order id
 * @param amount          order amount
 * @param createdAt       booking creation time (ISO-8601)
 */
@Schema(description = "Payment order never verified by the client.")
public record UnverifiedPaymentItem(Long bookingId, String clientTxnId, String razorpayOrderId, Money amount, String createdAt) {
}
