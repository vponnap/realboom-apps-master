package com.railcab.train.reconciliation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.booking.repository.TrainBookingRepository;
import com.railcab.train.cancellation.CancellationJson;
import com.railcab.train.irctc.IrctcBookingStatusLookup.IrctcBookingStatus;
import com.railcab.train.irctc.IrctcBookingStatusLookup.Outcome;
import com.railcab.train.reconciliation.ReconciliationDecider.Action;
import com.railcab.train.reconciliation.ReconciliationDecider.Decision;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Iterator;
import java.util.Map;

import static com.railcab.train.reconciliation.ReconciliationConstants.*;

/**
 * Database side of reconciliation: one short transaction that re-reads the booking, re-decides against the
 * fresh row and writes the result. It never talks to IRCTC or the payment gateway. An
 * {@link org.springframework.dao.OptimisticLockingFailureException} propagates so the caller can re-read and
 * re-decide.
 */
@Service
public class ReconciliationStore {

    private final TrainBookingRepository bookings;
    private final ReconciliationDecider decider;

    /**
     * Creates the store.
     *
     * @param bookings booking port
     * @param decider  the decision function
     */
    public ReconciliationStore(TrainBookingRepository bookings, ReconciliationDecider decider) {
        this.bookings = bookings;
        this.decider = decider;
    }

    /** Whether the write happened. */
    public enum Result { APPLIED, NOT_FOUND, NOT_RECONCILABLE }

    /**
     * What an apply did.
     *
     * @param result       whether anything was written
     * @param decision     the decision (null unless APPLIED)
     * @param booking      the booking after the write (or as read)
     * @param confirmedNow true when this call moved the booking to SUCCESS (so the customer is told once)
     */
    public record Applied(Result result, Decision decision, TrainBooking booking, boolean confirmedNow) {
    }

    /**
     * Applies IRCTC's answer to a booking that is still reconcilable.
     *
     * @param bookingId the booking
     * @param status    IRCTC's answer
     * @param now       current time
     * @param actor     who triggered it ({@code system} or an admin id)
     */
    @Transactional
    public Applied apply(Long bookingId, IrctcBookingStatus status, OffsetDateTime now, String actor) {
        TrainBooking booking = bookings.findById(bookingId).orElse(null);
        if (booking == null) {
            return new Applied(Result.NOT_FOUND, null, null, false);
        }
        if (!ReconciliationDecider.isReconcilable(booking)) {
            return new Applied(Result.NOT_RECONCILABLE, null, booking, false);
        }
        Decision d = decider.decide(booking, status, now);
        boolean wasSuccess = IRCTC_SUCCESS.equalsIgnoreCase(booking.getIrctcBookingStatus());
        boolean noRefundBefore = ReconciliationDecider.noRefundYet(booking);

        booking.setIrctcBookingStatus(d.irctcStatus());
        booking.setReconciliationStatus(d.reconciliationStatus());
        booking.setReconciliationNotes(d.notes());
        booking.setAttemptsCount(d.attemptNumber());
        booking.setLastReconciliationAt(now);
        booking.setNextReconciliationAt(d.nextReconciliationAt());
        booking.setUpdatedBy(actor);

        if (d.action() == Action.CONFIRMED) {
            if (status.pnr() != null) {
                booking.setPnr(status.pnr());
            }
            if (status.reservationId() != null) {
                booking.setReservationId(status.reservationId());
            }
            if (status.transactionId() != null) {
                booking.setTransactionId(status.transactionId());
            }
            mergeResponse(booking, status.raw());
            if (noRefundBefore) {
                booking.setRefundFlaggedAt(null);
            }
        } else if (d.action() == Action.FAILED && status.reservationId() != null) {
            booking.setReservationId(status.reservationId());
        }
        if (d.flagRefund() && booking.getRefundFlaggedAt() == null) {
            booking.setRefundFlaggedAt(now);
        }
        TrainBooking saved = bookings.saveAndFlush(booking);
        boolean confirmedNow = d.action() == Action.CONFIRMED && status.outcome() == Outcome.SUCCESS && !wasSuccess;
        return new Applied(Result.APPLIED, d, saved, confirmedNow);
    }

    /** Merges IRCTC's non-null fields into the stored booking response (keeping existing values otherwise). */
    private static void mergeResponse(TrainBooking booking, JsonNode raw) {
        if (raw == null || !raw.isObject()) {
            return;
        }
        JsonNode existing = CancellationJson.parse(booking.getBookingResponse());
        ObjectNode merged = existing.isObject() ? ((ObjectNode) existing).deepCopy()
                : com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.objectNode();
        Iterator<Map.Entry<String, JsonNode>> fields = raw.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> e = fields.next();
            if (!e.getValue().isNull()) {
                merged.set(e.getKey(), e.getValue());
            }
        }
        booking.setBookingResponse(merged.toString());
    }
}
