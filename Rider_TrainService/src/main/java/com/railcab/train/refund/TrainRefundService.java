package com.railcab.train.refund;

import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.booking.repository.TrainBookingRepository;
import com.railcab.train.cancellation.persistence.TrainCancellation;
import com.railcab.train.cancellation.repository.TrainCancellationRepository;
import com.railcab.train.common.TrainException;
import com.railcab.train.notification.TrainNotifier;
import com.railcab.train.notification.TrainNotifier.Event;
import com.railcab.train.notification.TrainNotifier.Recipient;
import com.railcab.train.payment.TrainPaymentGateway;
import com.railcab.train.payment.TrainPaymentGateway.GatewayRefund;
import com.railcab.train.refund.RefundEligibility.Block;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionOperations;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.Map;

/**
 * The refund engine. A refund never reaches the payment gateway unless a {@code PROCESSING} marker with a
 * unique reference has been committed on the booking first:
 *
 * <ol>
 *   <li><b>Reserve</b> (short transaction, guarded by the booking's {@code @Version}): validate
 *       eligibility, move {@code refund_status} to {@code PROCESSING} and store the deterministic
 *       {@code refund_reference}. A concurrent request loses with
 *       {@link OptimisticLockingFailureException} and gets {@code PROCESSING}/{@code ALREADY_REFUNDED}
 *       without touching the gateway.</li>
 *   <li><b>Gateway call</b>, outside any transaction. The call is idempotent on the reference.</li>
 *   <li><b>Record</b> (short transaction): store the refund id, add to {@code refunded_amount} and set
 *       {@code REFUNDED} or {@code PROCESSING} per the gateway status. A gateway failure sets
 *       {@code FAILED}, which can be retried and reuses the same reference.</li>
 * </ol>
 *
 * <p>If the process dies between steps 1 and 3 the booking stays {@code PROCESSING}; a sync
 * ({@link RefundSyncUseCase}) replays the idempotent gateway call and completes the record.
 */
@Service
public class TrainRefundService implements TrainRefundUseCase, RefundSyncUseCase {

    private static final Logger log = LoggerFactory.getLogger(TrainRefundService.class);

    private final TrainBookingRepository bookings;
    private final TrainCancellationRepository cancellations;
    private final TrainPaymentGateway gateway;
    private final TrainNotifier notifier;
    private final TransactionOperations tx;

    /**
     * @param bookings      booking port
     * @param cancellations cancellation port
     * @param gateway       payment gateway port
     * @param notifier      user notification port
     * @param tx            transaction runner used for the two short database steps
     */
    public TrainRefundService(TrainBookingRepository bookings, TrainCancellationRepository cancellations,
                              TrainPaymentGateway gateway, TrainNotifier notifier, TransactionOperations tx) {
        this.bookings = bookings;
        this.cancellations = cancellations;
        this.gateway = gateway;
        this.notifier = notifier;
        this.tx = tx;
    }

    /** What step 1 produced: either a rejection or a committed marker ready for the gateway call. */
    private record Reservation(RefundOutcome rejection, Long bookingId, String paymentId, BigDecimal amount,
                               String reference, Recipient recipient, String clientTxnId, String pnr) {
        static Reservation rejected(RefundOutcome outcome) {
            return new Reservation(outcome, outcome.bookingId(), null, outcome.amount(), null, null, null, null);
        }
    }

    /** What step 3 produced and whether the customer should be told. */
    private record Applied(RefundOutcome outcome, boolean sendNotification) {
    }

    @Override
    public RefundOutcome refundUnticketedBooking(Long bookingId, String actor, boolean automatic) {
        Reservation reservation;
        try {
            reservation = tx.execute(status -> reserveUnticketed(bookingId, actor));
        } catch (OptimisticLockingFailureException concurrent) {
            return audit(actor, automatic, concurrentLoser(bookingId));
        }
        return proceed(reservation, actor, automatic, true);
    }

    @Override
    public RefundOutcome refundCancellation(Long cancellationId, String actor) {
        TrainCancellation cancellation = cancellations.findById(cancellationId)
                .orElseThrow(() -> TrainException.notFound("Cancellation not found"));
        Long bookingId = cancellation.getBookingId();
        Reservation reservation;
        try {
            reservation = tx.execute(status -> reserveCancellation(cancellation, actor));
        } catch (OptimisticLockingFailureException concurrent) {
            return audit(actor, false, concurrentLoser(bookingId));
        }
        return proceed(reservation, actor, false, true);
    }

    @Override
    public RefundOutcome syncProcessingRefund(Long bookingId, String actor) {
        TrainBooking booking = bookings.findById(bookingId)
                .orElseThrow(() -> TrainException.notFound("Booking not found"));
        String refundStatus = RefundEligibility.refundStatus(booking);
        if (!RefundConstants.STATUS_PROCESSING.equals(refundStatus)) {
            RefundOutcome outcome = RefundConstants.STATUS_REFUNDED.equals(refundStatus)
                    ? outcome(booking, Status.ALREADY_REFUNDED, RefundEligibility.nz(booking.getRefundedAmount()), "Refund already completed")
                    : outcome(booking, Status.NOT_ELIGIBLE, BigDecimal.ZERO, "No refund is in progress for this booking");
            return audit(actor, false, outcome);
        }
        BigDecimal amount = RefundEligibility.nz(booking.getRefundAmount());
        if (isBlank(booking.getRefundReference()) || isBlank(booking.getRazorpayPaymentId()) || amount.signum() <= 0) {
            log.error("train.refund.inconsistent booking={} reason=missing-reference-payment-or-amount", bookingId);
            return audit(actor, false, outcome(booking, Status.NOT_ELIGIBLE, amount,
                    "Refund record is incomplete; manual review required"));
        }
        Reservation reservation = new Reservation(null, booking.getId(), booking.getRazorpayPaymentId(), money(amount),
                booking.getRefundReference(), recipient(booking), booking.getClientTxnId(), booking.getPnr());
        return proceed(reservation, actor, false, false);
    }

    @Override
    public int syncAllProcessing(String actor) {
        int settled = 0;
        for (TrainBooking booking : bookings.findByRefundStatus(RefundConstants.STATUS_PROCESSING, RefundConstants.SYNC_BATCH_SIZE)) {
            try {
                if (syncProcessingRefund(booking.getId(), actor).status() == Status.REFUNDED) {
                    settled++;
                }
            } catch (RuntimeException e) {
                log.warn("train.refund.sync.error booking={} error={}", booking.getId(), e.getClass().getSimpleName());
            }
        }
        return settled;
    }

    /**
     * Builds the gateway idempotency reference. It depends only on the booking, what was refunded before
     * and the amount, so a retry of the same logical refund reuses it while a different refund (another
     * cancellation, another amount) gets a new one.
     *
     * @param bookingId       the booking
     * @param alreadyRefunded amount refunded before this request
     * @param amount          amount of this request
     * @return the reference, e.g. {@code RF-42-0-45000}
     */
    static String referenceFor(Long bookingId, BigDecimal alreadyRefunded, BigDecimal amount) {
        return RefundConstants.REFERENCE_PREFIX + bookingId + "-" + paise(alreadyRefunded) + "-" + paise(amount);
    }

    private static String paise(BigDecimal rupees) {
        return rupees.movePointRight(2).setScale(0, RoundingMode.HALF_UP).toBigInteger().toString();
    }

    // ---- step 1: reserve ----

    private Reservation reserveUnticketed(Long bookingId, String actor) {
        TrainBooking booking = bookings.findById(bookingId)
                .orElseThrow(() -> TrainException.notFound("Booking not found"));
        Block block = RefundEligibility.unticketedBlock(booking);
        if (block != null) {
            return Reservation.rejected(outcome(booking, block.status(), refundedOrZero(booking), block.message()));
        }
        BigDecimal refunded = money(RefundEligibility.nz(booking.getRefundedAmount()));
        BigDecimal amount = money(booking.getPaidAmount()).subtract(refunded);
        if (amount.signum() <= 0) {
            return Reservation.rejected(outcome(booking, Status.ALREADY_REFUNDED, refunded, "Nothing left to refund"));
        }
        return placeMarker(booking, refunded, amount, actor);
    }

    private Reservation reserveCancellation(TrainCancellation cancellation, String actor) {
        TrainBooking booking = bookings.findById(cancellation.getBookingId())
                .orElseThrow(() -> TrainException.notFound("Booking not found"));
        if (cancellation.getRefundAmount() == null || cancellation.getRefundAmount().signum() <= 0) {
            return Reservation.rejected(outcome(booking, Status.NOT_ELIGIBLE, BigDecimal.ZERO,
                    "This cancellation has no refund amount"));
        }
        Block block = RefundEligibility.cancellationBookingBlock(booking);
        if (block != null) {
            return Reservation.rejected(outcome(booking, block.status(), refundedOrZero(booking), block.message()));
        }
        BigDecimal paid = money(booking.getPaidAmount());
        BigDecimal refunded = money(RefundEligibility.nz(booking.getRefundedAmount()));
        BigDecimal owed = money(RefundEligibility.nz(cancellations.sumRefundAmountByBookingId(booking.getId())));
        BigDecimal pending = owed.subtract(refunded);
        if (pending.signum() <= 0) {
            return Reservation.rejected(outcome(booking, Status.ALREADY_REFUNDED, refunded,
                    "The refund owed for the cancellations has already been paid out"));
        }
        if (pending.compareTo(paid.subtract(refunded)) > 0) {
            return Reservation.rejected(outcome(booking, Status.NOT_ELIGIBLE, pending,
                    "Refund would exceed the amount paid; manual review required"));
        }
        return placeMarker(booking, refunded, pending, actor);
    }

    /** Commits the PROCESSING marker. {@code saveAndFlush} makes a lost optimistic lock surface here. */
    private Reservation placeMarker(TrainBooking booking, BigDecimal refunded, BigDecimal amount, String actor) {
        String reference = referenceFor(booking.getId(), refunded, amount);
        booking.setRefundStatus(RefundConstants.STATUS_PROCESSING);
        booking.setRefundReference(reference);
        booking.setRefundAmount(amount);
        booking.setRazorpayRefundId(null);
        booking.setUpdatedBy(actor);
        bookings.saveAndFlush(booking);
        return new Reservation(null, booking.getId(), booking.getRazorpayPaymentId(), amount, reference,
                recipient(booking), booking.getClientTxnId(), booking.getPnr());
    }

    /** The request that lost the optimistic lock: report what the winner left behind. */
    private RefundOutcome concurrentLoser(Long bookingId) {
        TrainBooking current = bookings.findById(bookingId).orElse(null);
        if (current != null && RefundConstants.STATUS_REFUNDED.equals(RefundEligibility.refundStatus(current))) {
            return outcome(current, Status.ALREADY_REFUNDED, refundedOrZero(current), "This booking has already been refunded");
        }
        return new RefundOutcome(bookingId, Status.PROCESSING, current == null ? BigDecimal.ZERO : RefundEligibility.nz(current.getRefundAmount()),
                current == null ? null : current.getRazorpayRefundId(), "Another refund request for this booking is in progress");
    }

    // ---- steps 2 and 3: gateway call and record ----

    private RefundOutcome proceed(Reservation reservation, String actor, boolean automatic, boolean markFailureOnError) {
        if (reservation.rejection() != null) {
            return audit(actor, automatic, reservation.rejection());
        }
        GatewayRefund gatewayRefund;
        try {
            gatewayRefund = gateway.refund(reservation.paymentId(), reservation.amount(), reservation.reference());
        } catch (RuntimeException e) {
            log.warn("train.refund.gateway-error booking={} reference={} error={}", reservation.bookingId(),
                    reservation.reference(), e.getClass().getSimpleName());
            RefundOutcome failed = markFailureOnError ? recordFailure(reservation, actor)
                    : new RefundOutcome(reservation.bookingId(), Status.FAILED, reservation.amount(), null,
                            "The payment gateway could not be reached; try again later");
            return audit(actor, automatic, failed);
        }
        Applied applied = recordResult(reservation, gatewayRefund, actor);
        if (applied.sendNotification()) {
            notifyCustomer(reservation, applied.outcome());
        }
        return audit(actor, automatic, applied.outcome());
    }

    private RefundOutcome recordFailure(Reservation reservation, String actor) {
        RefundOutcome failed = new RefundOutcome(reservation.bookingId(), Status.FAILED, reservation.amount(), null,
                "The payment gateway rejected or could not process the refund; it can be retried");
        try {
            inTransactionWithRetry(status -> {
                TrainBooking booking = bookings.findById(reservation.bookingId())
                        .orElseThrow(() -> TrainException.notFound("Booking not found"));
                if (reservation.reference().equals(booking.getRefundReference())
                        && RefundConstants.STATUS_PROCESSING.equals(RefundEligibility.refundStatus(booking))) {
                    booking.setRefundStatus(RefundConstants.STATUS_FAILED);
                    booking.setUpdatedBy(actor);
                    bookings.saveAndFlush(booking);
                }
                return Boolean.TRUE;
            });
        } catch (OptimisticLockingFailureException e) {
            log.error("train.refund.mark-failed-lost booking={} reference={} (left PROCESSING; sync will settle)",
                    reservation.bookingId(), reservation.reference());
        }
        return failed;
    }

    private Applied recordResult(Reservation reservation, GatewayRefund gatewayRefund, String actor) {
        try {
            return inTransactionWithRetry(status -> applyGatewayResult(reservation, gatewayRefund, actor));
        } catch (OptimisticLockingFailureException e) {
            // Money moved at the gateway but the database was busy. The PROCESSING marker is still in
            // place, so a sync replays the idempotent gateway call and completes the record.
            log.error("train.refund.record-lost booking={} reference={} (gateway accepted; sync will settle)",
                    reservation.bookingId(), reservation.reference());
            return new Applied(new RefundOutcome(reservation.bookingId(), Status.PROCESSING, reservation.amount(),
                    gatewayRefund.refundId(), "Refund accepted by the gateway; recording is pending"), false);
        }
    }

    private Applied applyGatewayResult(Reservation reservation, GatewayRefund gatewayRefund, String actor) {
        TrainBooking booking = bookings.findById(reservation.bookingId())
                .orElseThrow(() -> TrainException.notFound("Booking not found"));
        if (!reservation.reference().equals(booking.getRefundReference())
                || !RefundConstants.STATUS_PROCESSING.equals(RefundEligibility.refundStatus(booking))) {
            // Somebody else (a sync) already recorded this refund.
            Status current = RefundConstants.STATUS_REFUNDED.equals(RefundEligibility.refundStatus(booking))
                    ? Status.REFUNDED : Status.PROCESSING;
            return new Applied(new RefundOutcome(booking.getId(), current, reservation.amount(),
                    booking.getRazorpayRefundId(), "Refund already recorded"), false);
        }
        Status gatewayStatus = fromGateway(gatewayRefund.status());
        boolean counted = booking.getRazorpayRefundId() != null;
        BigDecimal refunded = money(RefundEligibility.nz(booking.getRefundedAmount()));

        if (gatewayStatus == Status.FAILED) {
            if (counted) {
                refunded = refunded.subtract(reservation.amount()).max(BigDecimal.ZERO);
                booking.setRefundedAmount(refunded);
                booking.setRazorpayRefundId(null);
            }
            booking.setRefundStatus(RefundConstants.STATUS_FAILED);
            booking.setUpdatedBy(actor);
            bookings.saveAndFlush(booking);
            return new Applied(new RefundOutcome(booking.getId(), Status.FAILED, reservation.amount(), null,
                    "The payment gateway reported the refund as failed"), false);
        }

        String refundId = isBlank(gatewayRefund.refundId()) ? reservation.reference() : gatewayRefund.refundId();
        if (!counted) {
            refunded = refunded.add(reservation.amount());
        }
        booking.setRefundedAmount(refunded);
        booking.setRazorpayRefundId(refundId);
        booking.setRefundAmount(reservation.amount());
        if (gatewayStatus == Status.REFUNDED) {
            booking.setRefundStatus(RefundConstants.STATUS_REFUNDED);
            booking.setRefundedAt(OffsetDateTime.now());
            boolean fullyRefunded = refunded.compareTo(money(booking.getPaidAmount())) >= 0;
            boolean fullyCancelled = RefundConstants.IRCTC_CANCELLED.equals(RefundEligibility.upper(booking.getIrctcBookingStatus()));
            if (fullyRefunded || fullyCancelled) {
                booking.setLocalPaymentStatus(RefundConstants.PAYMENT_REFUNDED);
            }
        } else {
            booking.setRefundStatus(RefundConstants.STATUS_PROCESSING);
        }
        booking.setUpdatedBy(actor);
        bookings.saveAndFlush(booking);
        return new Applied(new RefundOutcome(booking.getId(), gatewayStatus, reservation.amount(), refundId,
                gatewayStatus == Status.REFUNDED ? "Refund completed" : "Refund accepted and being processed"), true);
    }

    private static Status fromGateway(String gatewayStatus) {
        String s = gatewayStatus == null ? "" : gatewayStatus.trim().toLowerCase(Locale.ROOT);
        if (RefundConstants.GATEWAY_PROCESSED.equals(s)) {
            return Status.REFUNDED;
        }
        if (RefundConstants.GATEWAY_FAILED.equals(s)) {
            return Status.FAILED;
        }
        return Status.PROCESSING;
    }

    /** Runs a short transaction, retrying when a concurrent update wins the optimistic lock. */
    private <T> T inTransactionWithRetry(TransactionCallback<T> callback) {
        OptimisticLockingFailureException last = null;
        for (int attempt = 1; attempt <= RefundConstants.FINALIZE_ATTEMPTS; attempt++) {
            try {
                return tx.execute(callback);
            } catch (OptimisticLockingFailureException e) {
                last = e;
                log.warn("train.refund.retry attempt={}", attempt);
            }
        }
        throw last;
    }

    // ---- helpers ----

    private void notifyCustomer(Reservation reservation, RefundOutcome outcome) {
        Event event = outcome.status() == Status.REFUNDED ? Event.REFUND_COMPLETED : Event.REFUND_INITIATED;
        try {
            notifier.notifyUser(reservation.recipient(), event, Map.of(
                    "amount", outcome.amount().toPlainString(),
                    "clientTxnId", orEmpty(reservation.clientTxnId()),
                    "pnr", orEmpty(reservation.pnr())));
        } catch (RuntimeException e) {
            log.warn("train.refund.notify-error booking={} error={}", reservation.bookingId(), e.getClass().getSimpleName());
        }
    }

    /** Writes the audit line of a refund action (ids and outcome only, no personal data). */
    private RefundOutcome audit(String actor, boolean automatic, RefundOutcome outcome) {
        log.info("train.refund.action actor={} booking={} amount={} outcome={} automatic={}",
                actor, outcome.bookingId(), outcome.amount(), outcome.status(), automatic);
        return outcome;
    }

    private static RefundOutcome outcome(TrainBooking booking, Status status, BigDecimal amount, String message) {
        return new RefundOutcome(booking.getId(), status, amount, booking.getRazorpayRefundId(), message);
    }

    private static BigDecimal refundedOrZero(TrainBooking booking) {
        return RefundEligibility.nz(booking.getRefundedAmount());
    }

    private static Recipient recipient(TrainBooking booking) {
        return new Recipient(booking.getUserId(), booking.getContactEmail(), booking.getContactMobile());
    }

    private static BigDecimal money(BigDecimal value) {
        return RefundEligibility.nz(value).setScale(2, RoundingMode.HALF_UP);
    }

    private static String orEmpty(String value) {
        return value == null ? "" : value;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
