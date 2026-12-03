package com.railcab.train.admin.refund.dto;

import com.railcab.train.common.money.Money;
import java.math.BigDecimal;

/**
 * Result of the manual cancellation-refund action.
 *
 * @param bookingId        the booking
 * @param razorpayRefundId gateway refund id, null when none was created
 * @param refundAmount     rupees refunded by this request
 * @param totalRefunded    rupees refunded on the booking so far
 * @param status           REFUNDED, PROCESSING or ALREADY_REFUNDED
 * @param message          human-readable detail
 */
public record CancellationRefundActionResult(Long bookingId, String razorpayRefundId, Money refundAmount,
                                             Money totalRefunded, String status, String message) {
}
