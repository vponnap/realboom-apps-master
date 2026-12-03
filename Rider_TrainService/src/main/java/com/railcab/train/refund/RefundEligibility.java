package com.railcab.train.refund;

import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.refund.TrainRefundUseCase.Status;

import java.math.BigDecimal;
import java.util.Locale;

/**
 * Pure eligibility rules of the refund engine, shared by the engine and the admin views so the "refund"
 * button is only offered when the engine would accept the request.
 */
public final class RefundEligibility {

    /** Why a refund can not start: the outcome status to report and a human-readable reason. */
    public record Block(Status status, String message) {
    }

    private RefundEligibility() {
    }

    /**
     * Checks the "never ticketed" refund: IRCTC FAILED (so no PNR), payment captured with a Razorpay
     * payment id, and no refund already started or done.
     *
     * @param booking the booking
     * @return null when a refund may start, otherwise the reason it can not
     */
    public static Block unticketedBlock(TrainBooking booking) {
        String refundStatus = refundStatus(booking);
        if (RefundConstants.STATUS_REFUNDED.equals(refundStatus)
                || RefundConstants.PAYMENT_REFUNDED.equals(upper(booking.getLocalPaymentStatus()))) {
            return new Block(Status.ALREADY_REFUNDED, "This booking has already been refunded");
        }
        if (RefundConstants.STATUS_PROCESSING.equals(refundStatus)) {
            return new Block(Status.PROCESSING, "A refund for this booking is already in progress");
        }
        if (!RefundConstants.IRCTC_FAILED.equals(upper(booking.getIrctcBookingStatus()))) {
            return new Block(Status.NOT_ELIGIBLE, "Refund is only available when the IRCTC booking has failed");
        }
        if (!isBlank(booking.getPnr())) {
            return new Block(Status.NOT_ELIGIBLE, "Booking has a PNR; use the cancellation refund instead");
        }
        if (!RefundConstants.PAYMENT_PAID.equals(upper(booking.getLocalPaymentStatus()))) {
            return new Block(Status.NOT_ELIGIBLE, "Booking payment is not in a paid state");
        }
        if (isBlank(booking.getRazorpayPaymentId())) {
            return new Block(Status.NOT_ELIGIBLE, "No payment is recorded for this booking");
        }
        if (!RefundConstants.STARTABLE_STATUSES.contains(refundStatus)) {
            return new Block(Status.NOT_ELIGIBLE, "Refund state does not allow a new refund");
        }
        if (booking.getPaidAmount() == null || booking.getPaidAmount().signum() <= 0) {
            return new Block(Status.NOT_ELIGIBLE, "Unable to determine the paid amount");
        }
        return null;
    }

    /**
     * Convenience for views.
     *
     * @param booking the booking
     * @return true when {@link #unticketedBlock(TrainBooking)} finds no obstacle
     */
    public static boolean unticketedRefundable(TrainBooking booking) {
        return unticketedBlock(booking) == null;
    }

    /**
     * Checks the state of the booking behind a cancellation refund (the amount rules are checked by the
     * engine, which needs the cancellations).
     *
     * @param booking the booking
     * @return null when a refund may start, otherwise the reason it can not
     */
    public static Block cancellationBookingBlock(TrainBooking booking) {
        String refundStatus = refundStatus(booking);
        if (RefundConstants.STATUS_PROCESSING.equals(refundStatus)) {
            return new Block(Status.PROCESSING, "A refund for this booking is already in progress");
        }
        String payment = upper(booking.getLocalPaymentStatus());
        if (!RefundConstants.PAYMENT_PAID.equals(payment) && !RefundConstants.PAYMENT_REFUNDED.equals(payment)) {
            return new Block(Status.NOT_ELIGIBLE, "Booking payment is not in a paid state");
        }
        if (isBlank(booking.getRazorpayPaymentId())) {
            return new Block(Status.NOT_ELIGIBLE, "No payment is recorded for this booking");
        }
        if (!RefundConstants.STARTABLE_STATUSES.contains(refundStatus)
                && !RefundConstants.STATUS_REFUNDED.equals(refundStatus)) {
            return new Block(Status.NOT_ELIGIBLE, "Refund state does not allow a new refund");
        }
        if (booking.getPaidAmount() == null || booking.getPaidAmount().signum() <= 0) {
            return new Block(Status.NOT_ELIGIBLE, "Unable to determine the paid amount");
        }
        return null;
    }

    /** @return the refund status upper-cased, {@code NONE} when unset */
    public static String refundStatus(TrainBooking booking) {
        String s = upper(booking.getRefundStatus());
        return s.isEmpty() ? RefundConstants.STATUS_NONE : s;
    }

    /** @return the value upper-cased with a fixed locale, empty when null */
    public static String upper(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }

    /** @return the amount, zero when null */
    static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
