package com.railcab.train.admin.refund.dto;

import com.railcab.train.common.money.Money;
import java.math.BigDecimal;

/**
 * Result of the manual "refund a booking that never got a ticket" action.
 *
 * @param bookingId        the booking
 * @param razorpayRefundId gateway refund id, null when none was created
 * @param refundAmount     rupees refunded by this request
 * @param status           REFUNDED, PROCESSING or ALREADY_REFUNDED
 * @param message          human-readable detail
 */
public record RefundActionResult(Long bookingId, String razorpayRefundId, Money refundAmount, String status,
                                 String message) {
}
