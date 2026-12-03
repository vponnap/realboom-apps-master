package com.railcab.train.reconciliation;

import com.railcab.train.common.money.Amounts;
import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.booking.repository.TrainBookingRepository;
import com.railcab.train.cancellation.PendingCancellationSettler;
import com.railcab.train.common.PageResult;
import com.railcab.train.irctc.IrctcBookingStatusLookup.IrctcBookingStatus;
import com.railcab.train.irctc.IrctcBookingStatusLookup.Outcome;
import com.railcab.train.irctc.IrctcBookingStatusService;
import com.railcab.train.notification.TrainNotifier;
import com.railcab.train.notification.TrainNotifier.Event;
import com.railcab.train.notification.TrainNotifier.Recipient;
import com.railcab.train.reconciliation.ReconciliationDecider.Action;
import com.railcab.train.reconciliation.ReconciliationStore.Applied;
import com.railcab.train.reconciliation.ReconciliationStore.Result;
import com.railcab.train.reconciliation.dto.ReconciliationOutcome;
import com.railcab.train.reconciliation.dto.ReconciliationPendingItem;
import com.railcab.train.reconciliation.dto.ReconciliationQueueItem;
import com.railcab.train.reconciliation.dto.ReconciliationStatusResponse;
import com.railcab.train.reconciliation.dto.ReconciliationToggleResponse;
import com.railcab.train.reconciliation.dto.UnverifiedPaymentItem;
import com.railcab.train.refund.TrainRefundUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import static com.railcab.train.reconciliation.ReconciliationConstants.*;

/**
 * Settles bookings stuck at IRCTC status PENDING by asking IRCTC what happened, and keeps the money side
 * consistent.
 *
 * <p>Per booking: ask IRCTC (outside any transaction), then apply the answer in one short transaction
 * ({@link ReconciliationStore}), retrying on an optimistic-lock conflict by re-reading and re-deciding.
 * Afterwards, outside the transaction: notify {@code BOOKING_CONFIRMED} once on success; on a confirmed
 * failure with captured payment and no refund yet, flag the booking and (when
 * {@code railcab.train.refund.auto-enabled}) start the automatic refund. Cancellations whose IRCTC outcome was
 * unknown are settled in the same cycle. Cancelled tickets are never auto-refunded.
 *
 * <p>The pause flag set by the admin is per instance and lost on restart; the database lease
 * ({@link ReconciliationJob}) makes the execution itself single-instance.
 */
@Service
public class TrainReconciliationService implements ReconciliationUseCase {

    private static final Logger log = LoggerFactory.getLogger(TrainReconciliationService.class);

    private final TrainBookingRepository bookings;
    private final ReconciliationStore store;
    private final IrctcBookingStatusService irctcStatus;
    private final PendingCancellationSettler settler;
    private final TrainRefundUseCase refunds;
    private final TrainNotifier notifier;
    private final ReconciliationMetrics metrics;
    private final Clock clock;
    private final boolean enabled;
    private final long intervalMs;
    private final int batchSize;
    private final Duration minAge;
    private final Duration unverifiedAfter;
    private final boolean autoRefundEnabled;
    private final AtomicBoolean paused = new AtomicBoolean(false);

    /**
     * Creates the service.
     *
     * @param bookings          booking port
     * @param store             database side
     * @param irctcStatus       IRCTC status lookups
     * @param settler           settles unknown cancellations
     * @param refunds           refund use case
     * @param notifier          user notifications
     * @param metrics           counters
     * @param clockProvider     optional clock bean
     * @param enabled           {@code railcab.train.reconciliation.enabled}
     * @param intervalMs        {@code railcab.train.reconciliation.interval-ms}
     * @param batchSize         {@code railcab.train.reconciliation.batch-size}
     * @param minAgeSeconds     bookings younger than this are left to the booking flow
     * @param unverifiedMinutes age after which an unverified payment order is reported
     * @param autoRefundEnabled {@code railcab.train.refund.auto-enabled}
     */
    @Autowired
    public TrainReconciliationService(TrainBookingRepository bookings, ReconciliationStore store,
                                      IrctcBookingStatusService irctcStatus, PendingCancellationSettler settler,
                                      TrainRefundUseCase refunds, TrainNotifier notifier, ReconciliationMetrics metrics,
                                      ObjectProvider<Clock> clockProvider,
                                      @Value("${railcab.train.reconciliation.enabled:true}") boolean enabled,
                                      @Value("${railcab.train.reconciliation.interval-ms:60000}") long intervalMs,
                                      @Value("${railcab.train.reconciliation.batch-size:10}") int batchSize,
                                      @Value("${railcab.train.reconciliation.min-age-seconds:120}") long minAgeSeconds,
                                      @Value("${railcab.train.reconciliation.unverified-payment-minutes:30}") long unverifiedMinutes,
                                      @Value("${railcab.train.refund.auto-enabled:true}") boolean autoRefundEnabled) {
        this(bookings, store, irctcStatus, settler, refunds, notifier, metrics, clockProvider.getIfAvailable(Clock::systemUTC),
                enabled, intervalMs, batchSize, Duration.ofSeconds(minAgeSeconds), Duration.ofMinutes(unverifiedMinutes),
                autoRefundEnabled);
    }

    /** Test seam. */
    TrainReconciliationService(TrainBookingRepository bookings, ReconciliationStore store, IrctcBookingStatusService irctcStatus,
                               PendingCancellationSettler settler, TrainRefundUseCase refunds, TrainNotifier notifier,
                               ReconciliationMetrics metrics, Clock clock, boolean enabled, long intervalMs, int batchSize,
                               Duration minAge, Duration unverifiedAfter, boolean autoRefundEnabled) {
        this.bookings = bookings;
        this.store = store;
        this.irctcStatus = irctcStatus;
        this.settler = settler;
        this.refunds = refunds;
        this.notifier = notifier;
        this.metrics = metrics;
        this.clock = clock;
        this.enabled = enabled;
        this.intervalMs = intervalMs;
        this.batchSize = batchSize;
        this.minAge = minAge;
        this.unverifiedAfter = unverifiedAfter;
        this.autoRefundEnabled = autoRefundEnabled;
    }

    // ---- control ----

    /** True when the job should run on this instance: enabled by configuration and not paused by an admin. */
    public boolean isRunning() {
        return enabled && !paused.get();
    }

    /** Delay between runs. */
    public long intervalMs() {
        return intervalMs;
    }

    @Override
    public ReconciliationStatusResponse status() {
        return new ReconciliationStatusResponse(isRunning(), enabled, paused.get(), intervalMs, batchSize);
    }

    @Override
    public ReconciliationToggleResponse start() {
        paused.set(false);
        log.info("train.reconciliation.resumed enabled={}", enabled);
        return new ReconciliationToggleResponse(enabled ? "Reconciliation resumed on this instance"
                : "Reconciliation is disabled by configuration (railcab.train.reconciliation.enabled=false)", isRunning());
    }

    @Override
    public ReconciliationToggleResponse stop() {
        paused.set(true);
        log.info("train.reconciliation.paused");
        return new ReconciliationToggleResponse("Reconciliation paused on this instance", false);
    }

    // ---- cycle ----

    /** One cycle of the job: due bookings, unknown cancellations, flagged refunds, unverified payments. Never throws. */
    public void runCycle() {
        OffsetDateTime now = now();
        List<TrainBooking> due = bookings.findDueForReconciliation(now, batchSize);
        int processed = 0;
        for (TrainBooking b : due) {
            if (b.getCreatedAt() != null && Duration.between(b.getCreatedAt(), now).compareTo(minAge) < 0) {
                continue;
            }
            try {
                reconcile(b, SYSTEM_ACTOR);
                processed++;
            } catch (RuntimeException e) {
                log.error("train.reconciliation.booking-failed bookingId={} reason={}", b.getId(), e.getClass().getSimpleName());
            }
        }
        try {
            PendingCancellationSettler.Summary s = settler.settleBatch(batchSize);
            metrics.settle(s);
        } catch (RuntimeException e) {
            log.error("train.reconciliation.settle-failed reason={}", e.getClass().getSimpleName());
        }
        try {
            retryFlaggedRefunds();
        } catch (RuntimeException e) {
            log.error("train.reconciliation.refund-retry-failed reason={}", e.getClass().getSimpleName());
        }
        try {
            reportUnverifiedPayments();
        } catch (RuntimeException e) {
            log.error("train.reconciliation.unverified-scan-failed reason={}", e.getClass().getSimpleName());
        }
        log.debug("train.reconciliation.cycle due={} processed={}", due.size(), processed);
    }

    @Override
    public ReconciliationOutcome retry(Long bookingId, String actor) {
        TrainBooking booking = bookings.findById(bookingId).orElse(null);
        if (booking == null) {
            return new ReconciliationOutcome(bookingId, "NOT_FOUND", null, null, "Booking not found");
        }
        return reconcile(booking, actor);
    }

    /** Reconciles one booking: ask IRCTC, apply the answer, then notify / refund outside the transaction. */
    ReconciliationOutcome reconcile(TrainBooking booking, String actor) {
        if (!ReconciliationDecider.isReconcilable(booking)) {
            return new ReconciliationOutcome(booking.getId(), "ALREADY_SETTLED", booking.getIrctcBookingStatus(),
                    booking.getReconciliationStatus(), "Booking is not waiting for reconciliation");
        }
        IrctcBookingStatus answer = irctcStatus.lookup(booking.getClientTxnId());
        if ((answer.outcome() == Outcome.UNKNOWN || answer.outcome() == Outcome.PENDING)
                && booking.getPnr() != null && !booking.getPnr().isBlank()) {
            IrctcBookingStatus byPnr = irctcStatus.lookupByPnr(booking.getClientTxnId(), booking.getPnr());
            if (byPnr.outcome() == Outcome.SUCCESS) {
                answer = byPnr;
            }
        }

        Applied applied = null;
        for (int attempt = 0; attempt <= 2 && applied == null; attempt++) {
            try {
                applied = store.apply(booking.getId(), answer, now(), actor);
            } catch (OptimisticLockingFailureException e) {
                log.info("train.reconciliation.conflict bookingId={} attempt={}", booking.getId(), attempt);
            }
        }
        if (applied == null) {
            metrics.outcome("conflict");
            return new ReconciliationOutcome(booking.getId(), "CONFLICT", booking.getIrctcBookingStatus(),
                    booking.getReconciliationStatus(), "Booking changed concurrently; it will be retried");
        }
        if (applied.result() == Result.NOT_FOUND) {
            return new ReconciliationOutcome(booking.getId(), "NOT_FOUND", null, null, "Booking not found");
        }
        if (applied.result() == Result.NOT_RECONCILABLE) {
            return new ReconciliationOutcome(booking.getId(), "ALREADY_SETTLED", applied.booking().getIrctcBookingStatus(),
                    applied.booking().getReconciliationStatus(), "Booking is not waiting for reconciliation");
        }
        return afterCommit(applied, answer);
    }

    private ReconciliationOutcome afterCommit(Applied applied, IrctcBookingStatus answer) {
        TrainBooking b = applied.booking();
        ReconciliationDecider.Decision d = applied.decision();
        switch (d.action()) {
            case CONFIRMED:
                metrics.outcome("success");
                if (applied.confirmedNow()) {
                    notifyConfirmed(b);
                }
                break;
            case FAILED:
                metrics.outcome("failed");
                if (d.autoRefund()) {
                    autoRefund(b.getId());
                }
                break;
            case MANUAL_REVIEW:
                metrics.outcome("manual_review");
                log.warn("train.reconciliation.manual-review bookingId={} attempts={}", b.getId(), d.attemptNumber());
                break;
            default:
                metrics.outcome(answer.outcome() == Outcome.PENDING ? "pending" : "unknown");
                break;
        }
        return new ReconciliationOutcome(b.getId(), d.action().name(), b.getIrctcBookingStatus(),
                b.getReconciliationStatus(), d.notes());
    }

    // ---- money ----

    private void autoRefund(Long bookingId) {
        if (!autoRefundEnabled) {
            metrics.autoRefund("skipped");
            return;
        }
        try {
            TrainRefundUseCase.RefundOutcome outcome = refunds.refundUnticketedBooking(bookingId, SYSTEM_ACTOR, true);
            metrics.autoRefund("triggered");
            log.info("train.reconciliation.auto-refund bookingId={} status={}", bookingId, outcome.status());
        } catch (RuntimeException e) {
            // The booking stays flagged; retryFlaggedRefunds tries again on the next cycle.
            metrics.autoRefund("failed");
            log.error("train.reconciliation.auto-refund-failed bookingId={} reason={}", bookingId, e.getClass().getSimpleName());
        }
    }

    /** Retries flagged refunds that IRCTC confirmed as failed and whose earlier attempt did not complete. */
    void retryFlaggedRefunds() {
        if (!autoRefundEnabled) {
            return;
        }
        for (TrainBooking b : bookings.findFlaggedForRefund(batchSize)) {
            boolean retryable = IRCTC_FAILED.equalsIgnoreCase(b.getIrctcBookingStatus())
                    && RECON_COMPLETED.equals(b.getReconciliationStatus())
                    && ReconciliationDecider.isPaid(b)
                    && (b.getRefundStatus() == null || REFUND_NONE.equalsIgnoreCase(b.getRefundStatus())
                    || REFUND_FAILED.equalsIgnoreCase(b.getRefundStatus()));
            if (retryable) {
                autoRefund(b.getId());
            }
        }
    }

    // ---- unverified payments ----

    /** Counts payment orders never verified by the client (there is no gateway lookup by order, so only report). */
    void reportUnverifiedPayments() {
        List<TrainBooking> stuck = bookings.findPaymentPendingCreatedBefore(now().minus(unverifiedAfter), UNVERIFIED_SCAN_LIMIT);
        metrics.unverifiedPayments(stuck.size());
        if (!stuck.isEmpty()) {
            log.warn("train.reconciliation.unverified-payments count={} oldestBookingId={}", stuck.size(), stuck.get(0).getId());
        }
    }

    @Override
    public List<UnverifiedPaymentItem> unverifiedPayments() {
        return bookings.findPaymentPendingCreatedBefore(now().minus(unverifiedAfter), ADMIN_LIST_LIMIT).stream()
                .map(b -> new UnverifiedPaymentItem(b.getId(), b.getClientTxnId(), b.getRazorpayOrderId(),
                        Amounts.of(b.getTotalAmount(), b.getTotalAmountCurrency()),
                        str(b.getCreatedAt())))
                .toList();
    }

    // ---- admin lists ----

    @Override
    public List<ReconciliationPendingItem> pending() {
        return bookings.findPaidAwaitingIrctcUpdatedBefore(now(), ADMIN_LIST_LIMIT).stream()
                .map(b -> new ReconciliationPendingItem(b.getId(), b.getPnr() != null ? b.getPnr() : "-", str(b.getCreatedAt()),
                        Amounts.of(b.getTotalAmount(), b.getTotalAmountCurrency())))
                .toList();
    }

    @Override
    public PageResult<ReconciliationQueueItem> queue(String irctcStatus, int page, int size) {
        String status = irctcStatus == null || irctcStatus.isBlank() ? IRCTC_PENDING : irctcStatus.trim();
        PageResult<TrainBooking> p = bookings.findReconciliationQueue(status, page, Math.min(Math.max(size, 1), ADMIN_LIST_LIMIT));
        List<ReconciliationQueueItem> items = p.content().stream().map(t -> new ReconciliationQueueItem(t.getId(),
                t.getClientTxnId(), t.getPnr(), t.getIrctcBookingStatus(),
                t.getReconciliationStatus() != null ? t.getReconciliationStatus() : RECON_PENDING,
                t.getAttemptsCount() != null ? t.getAttemptsCount() : 0, str(t.getLastReconciliationAt()),
                str(t.getNextReconciliationAt()), t.getReconciliationNotes(), str(t.getCreatedAt()),
                str(t.getRefundFlaggedAt()))).toList();
        return new PageResult<>(items, p.totalElements(), p.totalPages(), p.size(), p.number(), p.numberOfElements(),
                p.first(), p.last(), p.empty());
    }

    // ---- helpers ----

    private void notifyConfirmed(TrainBooking b) {
        Map<String, String> params = new LinkedHashMap<>();
        put(params, "pnr", b.getPnr());
        put(params, "trainNumber", b.getTrainNo());
        put(params, "trainName", b.getTrainName());
        put(params, "journeyDate", b.getJourneyDate() == null ? null : b.getJourneyDate().toString());
        put(params, "fromStation", b.getFromStn());
        put(params, "toStation", b.getToStn());
        put(params, "amount", b.getPaidAmount() == null ? null : b.getPaidAmount().toPlainString());
        try {
            notifier.notifyUser(new Recipient(b.getUserId(), b.getContactEmail(), b.getContactMobile()), Event.BOOKING_CONFIRMED, params);
        } catch (RuntimeException e) {
            log.warn("train.notification.failed event={} reason={}", Event.BOOKING_CONFIRMED, e.getClass().getSimpleName());
        }
    }

    private static void put(Map<String, String> m, String k, String v) {
        if (v != null && !v.isBlank()) {
            m.put(k, v);
        }
    }

    private static String str(OffsetDateTime t) {
        return t == null ? null : t.toString();
    }

    private OffsetDateTime now() {
        return OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    }
}
