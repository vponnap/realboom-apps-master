package com.railcab.train.cancellation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.cancellation.persistence.TrainCancellation;
import com.railcab.train.cancellation.repository.TrainCancellationRepository;
import com.railcab.train.irctc.IrctcClient;
import com.railcab.train.irctc.IrctcResult;
import com.railcab.train.notification.TrainNotifier;
import com.railcab.train.notification.TrainNotifier.Event;
import com.railcab.train.notification.TrainNotifier.Recipient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.railcab.train.cancellation.CancellationConstants.*;
import static com.railcab.train.cancellation.CancellationJson.encode;

/**
 * Settles cancellations and TDR requests whose IRCTC outcome was unknown when the customer asked
 * (state {@code PENDING_VERIFICATION} / {@code TDR_PENDING_VERIFICATION}). Called by the reconciliation job.
 *
 * <p>A cancellation is settled by asking IRCTC for the refund details of its agent cancellation id: if IRCTC
 * lists the cancellation it is recorded exactly as a normal cancel; if IRCTC answers but has no record after a
 * grace period it is marked {@code CANCEL_REJECTED}; if IRCTC cannot be asked for a long time it is escalated
 * to {@code MANUAL_REVIEW}. IRCTC offers no lookup for a TDR request, so an unconfirmed TDR is escalated to
 * operations after the grace period instead of being guessed at.
 */
@Service
public class PendingCancellationSettler {

    private static final Logger log = LoggerFactory.getLogger(PendingCancellationSettler.class);
    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;

    private final TrainCancellationRepository cancellations;
    private final CancellationStore store;
    private final IrctcClient irctc;
    private final TrainNotifier notifier;
    private final Clock clock;

    /**
     * Creates the settler.
     *
     * @param cancellations cancellation port
     * @param store         database side
     * @param irctc         IRCTC transport
     * @param notifier      user notifications
     * @param clockProvider optional clock bean
     */
    @Autowired
    public PendingCancellationSettler(TrainCancellationRepository cancellations, CancellationStore store, IrctcClient irctc,
                                      TrainNotifier notifier, ObjectProvider<Clock> clockProvider) {
        this(cancellations, store, irctc, notifier, clockProvider.getIfAvailable(Clock::systemUTC));
    }

    /** Test seam with a fixed clock. */
    PendingCancellationSettler(TrainCancellationRepository cancellations, CancellationStore store, IrctcClient irctc,
                               TrainNotifier notifier, Clock clock) {
        this.cancellations = cancellations;
        this.store = store;
        this.irctc = irctc;
        this.notifier = notifier;
        this.clock = clock;
    }

    /**
     * What one pass did.
     *
     * @param checked      rows looked at
     * @param settled      cancellations IRCTC confirmed and now recorded
     * @param rejected     cancellations IRCTC has no record of
     * @param escalated    rows moved to manual review
     * @param stillPending rows left for the next pass
     */
    public record Summary(int checked, int settled, int rejected, int escalated, int stillPending) {
        /** Sum of two summaries. */
        public Summary plus(Summary o) {
            return new Summary(checked + o.checked, settled + o.settled, rejected + o.rejected,
                    escalated + o.escalated, stillPending + o.stillPending);
        }
    }

    /**
     * Settles up to {@code limit} unresolved cancellations and TDR requests. Never throws.
     *
     * @param limit maximum rows of each kind
     * @return what happened
     */
    public Summary settleBatch(int limit) {
        Summary total = new Summary(0, 0, 0, 0, 0);
        for (String status : List.of(STATUS_PENDING_VERIFICATION, STATUS_TDR_PENDING_VERIFICATION)) {
            List<TrainCancellation> rows;
            try {
                rows = cancellations.findByTdrStatus(status, 0, limit).content();
            } catch (RuntimeException e) {
                log.error("train.settle.query-failed status={} reason={}", status, e.getClass().getSimpleName());
                continue;
            }
            for (TrainCancellation row : rows) {
                try {
                    total = total.plus(STATUS_PENDING_VERIFICATION.equals(status) ? settleCancel(row) : settleTdr(row));
                } catch (RuntimeException e) {
                    log.error("train.settle.failed rowId={} reason={}", row.getId(), e.getClass().getSimpleName());
                    total = total.plus(new Summary(1, 0, 0, 0, 1));
                }
            }
        }
        return total;
    }

    private Summary settleCancel(TrainCancellation row) {
        Duration age = Duration.between(row.getCancelledAt().toInstant(), clock.instant());
        TrainBooking booking = store.findBooking(row.getBookingId()).orElse(null);
        String reservationId = booking == null ? null
                : CancellationJson.resolveReservationId(booking, CancellationJson.parse(booking.getBookingResponse()));
        if (booking == null || reservationId == null) {
            return age.compareTo(UNKNOWN_ESCALATE_AFTER) > 0 ? escalate(row) : pending();
        }
        IrctcResult result = irctc.getResult(irctc.properties().tktBaseUrl() + "/refunddetails/" + encode(reservationId),
                Map.of("agentCanId", row.getAgentCanTxnId()), IRCTC_TIMEOUT);
        if (!result.isOk()) {
            // IRCTC could not be asked (or refused to answer): keep waiting, escalate when it takes too long.
            return age.compareTo(UNKNOWN_ESCALATE_AFTER) > 0 ? escalate(row) : pending();
        }
        JsonNode body = result.body();
        JsonNode list = body.get("canList") != null && !body.get("canList").isNull()
                ? body.get("canList") : body.get("cancellationDetailList");
        List<JsonNode> listed = CancellationJson.arrayOrSingleton(list);
        if (listed.isEmpty()) {
            if (age.compareTo(UNKNOWN_CANCEL_GRACE) <= 0) {
                return pending();
            }
            boolean moved = move(row, Set.of(STATUS_PENDING_VERIFICATION), STATUS_CANCEL_REJECTED, body);
            log.info("train.settle.cancel-not-found rowId={} moved={}", row.getId(), moved);
            return moved ? new Summary(1, 0, 1, 0, 0) : pending();
        }
        ObjectNode synthetic = NODES.objectNode();
        synthetic.put("success", "true");
        synthetic.set("pnrNo", CancellationJson.nullSafe(listed.get(0).get("pnrNo")));
        BigDecimal refund = body.get("totalAmount") != null ? CancellationJson.toBigDecimal(body.get("totalAmount")) : null;
        BigDecimal deducted = BigDecimal.ZERO;
        BigDecimal summedRefund = BigDecimal.ZERO;
        for (JsonNode c : listed) {
            deducted = deducted.add(CancellationJson.num(c, "cashDeducted"));
            summedRefund = summedRefund.add(CancellationJson.num(c, "refundAmount"));
        }
        synthetic.put("refundAmount", refund != null ? refund : summedRefund);
        synthetic.put("cancellationCharges", deducted);
        synthetic.set("settledFrom", CancellationJson.nullSafe(body));

        CancellationStore.Completed done;
        try {
            done = retry(() -> store.completeCancel(row.getId(), synthetic, null, clock.instant(), SYSTEM_ACTOR));
        } catch (DataAccessException e) {
            log.error("train.settle.record-failed rowId={} reason={}", row.getId(), e.getClass().getSimpleName());
            return pending();
        }
        if (done.newlyDone()) {
            notifyCancelled(done.booking(), done.row());
        }
        return new Summary(1, done.newlyDone() ? 1 : 0, 0, 0, 0);
    }

    private Summary settleTdr(TrainCancellation row) {
        Duration age = Duration.between(row.getCancelledAt().toInstant(), clock.instant());
        return age.compareTo(UNKNOWN_CANCEL_GRACE) > 0 ? escalate(row) : pending();
    }

    private Summary escalate(TrainCancellation row) {
        boolean moved = move(row, Set.of(STATUS_PENDING_VERIFICATION, STATUS_TDR_PENDING_VERIFICATION), STATUS_MANUAL_REVIEW, null);
        log.warn("train.settle.escalated rowId={} bookingId={} moved={}", row.getId(), row.getBookingId(), moved);
        return moved ? new Summary(1, 0, 0, 1, 0) : pending();
    }

    private static Summary pending() {
        return new Summary(1, 0, 0, 0, 1);
    }

    private boolean move(TrainCancellation row, Set<String> from, String to, JsonNode response) {
        try {
            return retry(() -> store.moveCancellation(row.getId(), from, to, response, SYSTEM_ACTOR));
        } catch (DataAccessException e) {
            log.error("train.settle.move-failed rowId={} reason={}", row.getId(), e.getClass().getSimpleName());
            return false;
        }
    }

    private void notifyCancelled(TrainBooking booking, TrainCancellation row) {
        Map<String, String> params = new LinkedHashMap<>();
        if (booking.getPnr() != null) {
            params.put("pnr", booking.getPnr());
        }
        params.put("trainNumber", booking.getTrainNo());
        if (row.getRefundAmount() != null) {
            params.put("refundAmount", row.getRefundAmount().toPlainString());
        }
        try {
            notifier.notifyUser(new Recipient(booking.getUserId(), booking.getContactEmail(), booking.getContactMobile()),
                    Event.BOOKING_CANCELLED, params);
        } catch (RuntimeException e) {
            log.warn("train.notification.failed event={} reason={}", Event.BOOKING_CANCELLED, e.getClass().getSimpleName());
        }
    }

    private static <T> T retry(java.util.function.Supplier<T> action) {
        OptimisticLockingFailureException last = null;
        for (int attempt = 0; attempt <= MAX_OPTIMISTIC_RETRIES; attempt++) {
            try {
                return action.get();
            } catch (OptimisticLockingFailureException e) {
                last = e;
            }
        }
        throw last;
    }

    /** Current time as a timestamp, for tests that compare against row times. */
    OffsetDateTime nowOffset() {
        return OffsetDateTime.ofInstant(clock.instant(), java.time.ZoneOffset.UTC);
    }
}
