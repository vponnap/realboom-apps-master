package com.railcab.train.booking;

import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.booking.repository.TrainBookingRepository;
import com.railcab.train.common.TrainException;
import com.railcab.train.irctc.IrctcBookingStatusLookup.IrctcBookingStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;

/**
 * The short database transactions of the booking flow. Each method is one small transaction around
 * DB work only: callers invoke IRCTC and the payment gateway <em>outside</em> these methods, never
 * from inside them.
 */
@Component
public class BookingWriter {

    private final TrainBookingRepository repository;

    /**
     * @param repository the booking port
     */
    public BookingWriter(TrainBookingRepository repository) {
        this.repository = repository;
    }

    /** What {@link #applyIrctcOutcome} did. */
    public record AppliedOutcome(TrainBooking booking, String irctcStatus, boolean changed) {
    }

    /**
     * Inserts a new PENDING booking and flushes, so a unique-constraint clash surfaces here.
     *
     * @param booking the new booking
     * @return the saved booking
     * @throws org.springframework.dao.DataIntegrityViolationException when the client txn id already exists
     */
    @Transactional
    public TrainBooking insertPending(TrainBooking booking) {
        return repository.saveAndFlush(booking);
    }

    /**
     * Stores the Razorpay order id, unless one is already stored (a concurrent retry won): in that case
     * the stored booking is returned unchanged.
     *
     * @param bookingId the booking
     * @param orderId   the order id
     * @param actor     who is acting (user id)
     * @return the booking as stored
     */
    @Transactional
    public TrainBooking attachOrder(Long bookingId, String orderId, String actor) {
        TrainBooking b = repository.findById(bookingId).orElseThrow(() -> TrainException.notFound("Booking not found"));
        if (b.getRazorpayOrderId() != null) {
            return b;
        }
        b.setRazorpayOrderId(orderId);
        b.setUpdatedBy(actor);
        return repository.saveAndFlush(b);
    }

    /**
     * Marks the booking PAID with the verified payment.
     *
     * @param bookingId the booking
     * @param paymentId the verified payment id
     * @param now       verification time
     * @param actor     who is acting (user id)
     * @return the saved booking
     * @throws org.springframework.dao.DataIntegrityViolationException when the payment id is used by another booking
     * @throws org.springframework.dao.OptimisticLockingFailureException when the booking changed concurrently
     */
    @Transactional
    public TrainBooking markPaid(Long bookingId, String paymentId, OffsetDateTime now, String actor) {
        TrainBooking b = repository.findById(bookingId).orElseThrow(() -> TrainException.notFound("Booking not found"));
        b.setLocalPaymentStatus(BookingConstants.PAYMENT_PAID);
        b.setRazorpayPaymentId(paymentId);
        b.setPaymentVerifiedAt(now);
        b.setUpdatedBy(actor);
        return repository.saveAndFlush(b);
    }

    /**
     * Records what IRCTC really reported for a booking. SUCCESS stores the ticket data; FAILED marks the
     * booking failed and flags the captured payment for refund; PENDING / UNKNOWN leave it PENDING and
     * schedule an immediate reconciliation. A booking already SUCCESS or CANCELLED is never changed.
     *
     * @param clientTxnId the booking reference
     * @param status      IRCTC's answer
     * @param now         current time
     * @return what was applied
     */
    @Transactional
    public AppliedOutcome applyIrctcOutcome(String clientTxnId, IrctcBookingStatus status, OffsetDateTime now) {
        TrainBooking b = repository.findByClientTxnId(clientTxnId).orElseThrow(() -> TrainException.notFound("Booking not found"));
        String current = b.getIrctcBookingStatus();
        if (BookingConstants.IRCTC_SUCCESS.equalsIgnoreCase(current) || BookingConstants.IRCTC_CANCELLED.equalsIgnoreCase(current)) {
            return new AppliedOutcome(b, current, false);
        }
        b.setUpdatedBy(BookingConstants.SYSTEM_ACTOR);
        switch (status.outcome()) {
            case SUCCESS -> {
                if (status.pnr() == null || status.pnr().isBlank()) {
                    return schedulePending(b, now);
                }
                b.setIrctcBookingStatus(BookingConstants.IRCTC_SUCCESS);
                b.setPnr(status.pnr().trim());
                if (status.reservationId() != null && !status.reservationId().isBlank()) {
                    b.setReservationId(status.reservationId().trim());
                }
                if (status.transactionId() != null && !status.transactionId().isBlank()) {
                    b.setTransactionId(status.transactionId().trim());
                }
                storeRaw(b, status);
                return new AppliedOutcome(repository.save(b), BookingConstants.IRCTC_SUCCESS, true);
            }
            case FAILED -> {
                b.setIrctcBookingStatus(BookingConstants.IRCTC_FAILED);
                storeRaw(b, status);
                if (BookingConstants.PAYMENT_PAID.equalsIgnoreCase(b.getLocalPaymentStatus()) && b.getRefundFlaggedAt() == null) {
                    b.setRefundFlaggedAt(now);
                }
                return new AppliedOutcome(repository.save(b), BookingConstants.IRCTC_FAILED, true);
            }
            default -> {
                return schedulePending(b, now);
            }
        }
    }

    private AppliedOutcome schedulePending(TrainBooking b, OffsetDateTime now) {
        b.setNextReconciliationAt(now);
        return new AppliedOutcome(repository.save(b), BookingConstants.IRCTC_PENDING, true);
    }

    private static void storeRaw(TrainBooking b, IrctcBookingStatus status) {
        if (status.raw() != null && !status.raw().isNull()) {
            b.setBookingResponse(status.raw().toString());
        }
    }
}
