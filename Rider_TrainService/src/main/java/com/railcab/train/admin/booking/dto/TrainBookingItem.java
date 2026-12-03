package com.railcab.train.admin.booking.dto;

import com.railcab.train.common.money.Money;
import java.math.BigDecimal;
import java.util.List;

/**
 * A booking row of the admin list and detail screens. Field names match the Aditya admin API; the
 * trailing refund fields are additions of the refund engine.
 */
public record TrainBookingItem(String id, String pnr, String userName, String userPhone, String userId,
                               String trainNumber, String trainName, String journeyDate, String from,
                               String fromName, String to, String toName, String travelClass,
                               List<PassengerItem> passengers, Money amount, FareBreakdown fare,
                               List<PriceBreakdownItem> priceBreakdown, String paymentStatus, String paymentMethod,
                               String transactionId, String razorpayOrderId, String razorpayPaymentId,
                               String razorpayRefundId, boolean refundEligible, Money refundAmount,
                               String refundedAt, String failureReason, String bookingStatus, String bookingDate,
                               String irctcUser, String irctcTxnId, String boardingPoint, int distance, String quota,
                               String refundStatus, Money refundedAmount, String refundFlaggedAt) {
}
