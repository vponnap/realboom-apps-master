package com.railcab.train.reconciliation;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.irctc.IrctcBookingStatusLookup.IrctcBookingStatus;
import com.railcab.train.irctc.IrctcBookingStatusLookup.Outcome;

import java.time.OffsetDateTime;

import static com.railcab.train.reconciliation.ReconciliationConstants.*;

/**
 * The reconciliation decision, as a pure function of the booking and what IRCTC said. Keeping it free of
 * I/O makes every branch unit-testable.
 *
 * <ul>
 *   <li>SUCCESS: the booking is ticketed.</li>
 *   <li>FAILED: IRCTC says the booking failed; if the customer's payment was captured and nothing was refunded
 *       yet, flag it for refund (and let the caller start the automatic refund).</li>
 *   <li>PENDING / UNKNOWN: ask again later with exponential backoff; after the attempt limit hand the booking
 *       to operations ({@code MANUAL_REVIEW}), never an automatic refund, because it may still have a ticket.</li>
 * </ul>
 */
public final class ReconciliationDecider {

    private final ReconciliationPolicy policy;

    /**
     * Creates the decider.
     *
     * @param policy backoff and attempt limit
     */
    public ReconciliationDecider(ReconciliationPolicy policy) {
        this.policy = policy;
    }

    /** What to do with the booking. */
    public enum Action { CONFIRMED, FAILED, STILL_PENDING, MANUAL_REVIEW }

    /**
     * The decision.
     *
     * @param action                what happened
     * @param irctcStatus           new {@code irctc_booking_status}
     * @param reconciliationStatus  new {@code reconciliation_status}
     * @param notes                 new {@code reconciliation_notes}
     * @param nextReconciliationAt  next check, or null when settled
     * @param flagRefund            true when {@code refund_flagged_at} should be set (paid, nothing refunded yet)
     * @param autoRefund            true when the automatic refund may be started (IRCTC confirmed FAILED)
     * @param attemptNumber         attempt that just ran
     */
    public record Decision(Action action, String irctcStatus, String reconciliationStatus, String notes,
                           OffsetDateTime nextReconciliationAt, boolean flagRefund, boolean autoRefund, int attemptNumber) {
    }

    /**
     * Decides what to do after asking IRCTC.
     *
     * @param booking the booking as stored
     * @param status  IRCTC's answer
     * @param now     current time
     * @return the decision
     */
    public Decision decide(TrainBooking booking, IrctcBookingStatus status, OffsetDateTime now) {
        int attempt = (booking.getAttemptsCount() == null ? 0 : booking.getAttemptsCount()) + 1;
        boolean wasManual = RECON_MANUAL_REVIEW.equals(booking.getReconciliationStatus());
        boolean refundable = isPaid(booking) && noRefundYet(booking);

        switch (status.outcome()) {
            case SUCCESS: {
                String note = "Reconciled with IRCTC: ticket issued (attempt " + attempt + ")";
                if (!noRefundYet(booking)) {
                    note += ". WARNING: a refund was already started for this ticketed booking; operations must review";
                }
                return new Decision(Action.CONFIRMED, IRCTC_SUCCESS, RECON_COMPLETED, note, null, false, false, attempt);
            }
            case FAILED: {
                String reason = failureReason(status.raw());
                String note = "Reconciled with IRCTC: booking failed (attempt " + attempt + ")"
                        + (reason == null ? "" : ": " + reason);
                return new Decision(Action.FAILED, IRCTC_FAILED, RECON_COMPLETED, note, null, refundable, refundable, attempt);
            }
            default:
                break;
        }

        String what = status.outcome() == Outcome.PENDING
                ? "IRCTC has the reservation but no final result" : "IRCTC could not confirm the booking";
        if (wasManual) {
            // Already handed to operations; keep it there, just record that a retry did not settle it.
            return new Decision(Action.MANUAL_REVIEW, booking.getIrctcBookingStatus(), RECON_MANUAL_REVIEW,
                    what + " (manual retry, attempt " + attempt + ")", null, false, false, attempt);
        }
        if (policy.isExhausted(attempt)) {
            return new Decision(Action.MANUAL_REVIEW, IRCTC_FAILED, RECON_MANUAL_REVIEW,
                    what + " after " + attempt + " attempts; needs manual review before any refund", null, refundable, false, attempt);
        }
        return new Decision(Action.STILL_PENDING, IRCTC_PENDING, RECON_PENDING, what + " (attempt " + attempt + ")",
                policy.nextCheck(attempt, now), false, false, attempt);
    }

    /** True when the booking can be reconciled: still PENDING at IRCTC, or handed to manual review. */
    public static boolean isReconcilable(TrainBooking booking) {
        return IRCTC_PENDING.equalsIgnoreCase(booking.getIrctcBookingStatus())
                || RECON_MANUAL_REVIEW.equals(booking.getReconciliationStatus());
    }

    /** True when the customer's payment was captured. */
    public static boolean isPaid(TrainBooking booking) {
        return PAYMENT_PAID.equalsIgnoreCase(booking.getLocalPaymentStatus());
    }

    /** True when no refund was started yet. */
    public static boolean noRefundYet(TrainBooking booking) {
        String refundStatus = booking.getRefundStatus();
        return (refundStatus == null || REFUND_NONE.equalsIgnoreCase(refundStatus))
                && booking.getRazorpayRefundId() == null && booking.getRefundReference() == null;
    }

    private static String failureReason(JsonNode raw) {
        if (raw == null) {
            return null;
        }
        for (String field : new String[] {"bookingErrorMessage", "statusMessage"}) {
            JsonNode v = raw.get(field);
            if (v != null && !v.isNull() && !v.asText().isBlank()) {
                String text = v.asText().trim();
                return text.length() > MAX_REASON_LENGTH ? text.substring(0, MAX_REASON_LENGTH) : text;
            }
        }
        return null;
    }
}
