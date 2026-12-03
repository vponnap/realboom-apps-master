package com.railcab.train.cancellation;

import com.railcab.train.common.money.Amounts;
import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.cancellation.CancellationStore.Mode;
import com.railcab.train.cancellation.CancellationStore.Prepared;
import com.railcab.train.cancellation.dto.CancelRequest;
import com.railcab.train.cancellation.dto.FileTdrRequest;
import com.railcab.train.cancellation.persistence.TrainCancellation;
import com.railcab.train.common.TrainException;
import com.railcab.train.irctc.IrctcClient;
import com.railcab.train.irctc.IrctcConstants;
import com.railcab.train.irctc.IrctcResult;
import com.railcab.train.notification.TrainNotifier;
import com.railcab.train.notification.TrainNotifier.Event;
import com.railcab.train.notification.TrainNotifier.Recipient;
import com.railcab.train.station.StationDirectory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import static com.railcab.train.cancellation.CancellationConstants.*;
import static com.railcab.train.cancellation.CancellationJson.encode;
import static com.railcab.train.cancellation.CancellationJson.firstNonBlank;
import static com.railcab.train.cancellation.CancellationJson.plain;
import static com.railcab.train.cancellation.CancellationJson.text;
import static com.railcab.train.cancellation.CancellationJson.textOrEmpty;

/**
 * Post-booking IRCTC servicing (cancel, TDR, boarding point, Vikalp, enquiries).
 *
 * <p>Rules that matter:
 * <ul>
 *   <li>Every booking is addressed by booking id AND the caller's user id; a mismatch is a 404.</li>
 *   <li>The IRCTC call is never inside a database transaction. A cancel is first reserved as a
 *       {@code PENDING_VERIFICATION} row under a deterministic agent cancellation id, then IRCTC is called,
 *       then the result is recorded in a second short transaction. A retry of the same request therefore
 *       finds the same row and never cancels twice; the unique {@code agent_can_txn_id} is the backstop.</li>
 *   <li>A timeout, transport failure or open circuit means the outcome at IRCTC is unknown. It is reported as
 *       "being confirmed" (never as success, never as plain failure) and reconciliation settles it later. An
 *       HTTP error status from IRCTC is a definite rejection.</li>
 *   <li>An optimistic-lock conflict is retried by re-reading and re-deciding, at most
 *       {@value CancellationConstants#MAX_OPTIMISTIC_RETRIES} times, and never overwrites a newer row.</li>
 *   <li>Notifications are sent after the data is committed. Cancelled tickets are NOT refunded here: refunds
 *       are an explicit admin action.</li>
 * </ul>
 */
@Service
public class TrainCancellationService implements TrainCancellationUseCase {

    private static final Logger log = LoggerFactory.getLogger(TrainCancellationService.class);

    private final CancellationStore store;
    private final CancellationChargesService chargesService;
    private final IrctcClient irctc;
    private final StationDirectory stations;
    private final TrainNotifier notifier;
    private final Clock clock;

    /**
     * Creates the service.
     *
     * @param store          database side of the flows
     * @param chargesService charge enquiries
     * @param irctc          IRCTC transport
     * @param stations       station names for responses
     * @param notifier       user notifications
     * @param clockProvider  optional clock bean
     */
    @Autowired
    public TrainCancellationService(CancellationStore store, CancellationChargesService chargesService, IrctcClient irctc,
                                    StationDirectory stations, TrainNotifier notifier, ObjectProvider<Clock> clockProvider) {
        this(store, chargesService, irctc, stations, notifier, clockProvider.getIfAvailable(Clock::systemUTC));
    }

    /** Test seam with a fixed clock. */
    TrainCancellationService(CancellationStore store, CancellationChargesService chargesService, IrctcClient irctc,
                             StationDirectory stations, TrainNotifier notifier, Clock clock) {
        this.store = store;
        this.chargesService = chargesService;
        this.irctc = irctc;
        this.stations = stations;
        this.notifier = notifier;
        this.clock = clock;
    }

    // ---- charges ----

    @Override
    public LifecycleOutput cancellationCharges(ChargesInput input) {
        return chargesService.charges(input.userId(), input.request());
    }

    // ---- cancel ----

    @Override
    public LifecycleOutput cancel(CancelInput input) {
        String token = input.request().psgnToken();
        requireValidToken(token);
        return runCancel(input.bookingId(), token, input.userId(),
                () -> store.prepareCancel(input.bookingId(), input.userId(), token));
    }

    @Override
    public LifecycleOutput adminCancellationCharges(AdminChargesInput input) {
        return chargesService.chargesForAdmin(input.bookingId(), input.psgnToken());
    }

    @Override
    public LifecycleOutput adminCancel(AdminCancelInput input) {
        requireValidToken(input.psgnToken());
        return runCancel(input.bookingId(), input.psgnToken(), input.adminId(),
                () -> store.prepareCancelAsAdmin(input.bookingId(), input.adminId(), input.psgnToken(), input.reason()));
    }

    private static void requireValidToken(String token) {
        if (token == null || !PSGN_TOKEN_PATTERN.matcher(token).matches()) {
            throw new TrainException("psgnToken must be exactly 6 characters of 'Y' or 'N'");
        }
    }

    /** Shared cancel flow of the owner and admin entry points; they differ only in how the row is reserved. */
    private LifecycleOutput runCancel(Long bookingId, String token, String actor, Supplier<Prepared> reserve) {
        Prepared prepared;
        try {
            prepared = reserve.get();
        } catch (DataIntegrityViolationException e) {
            // A concurrent identical request reserved the same agent cancellation id first.
            return store.findInFlightCancel(bookingId, token)
                    .map(row -> pendingCancel(row, bookingId))
                    .orElseThrow(() -> TrainException.conflict("A cancellation for these passengers is already in progress"));
        }
        switch (prepared.mode()) {
            case ALREADY_CANCELLED:
                return alreadyCancelled(prepared.booking());
            case IN_PROGRESS:
                return pendingCancel(prepared.row(), bookingId);
            case ALREADY_DONE:
                return cancelledOutput(prepared.booking(), prepared.row(), "Passengers already cancelled", null);
            default:
                return callIrctcCancel(bookingId, actor, prepared);
        }
    }

    private LifecycleOutput callIrctcCancel(Long bookingId, String actor, Prepared prepared) {
        TrainCancellation row = prepared.row();
        String url = irctc.properties().tktBaseUrl() + "/cancel/" + encode(prepared.reservationId()) + "/"
                + row.getAgentCanTxnId() + "/" + row.getPsgnToken();
        IrctcResult result = irctc.getResult(url, null, IRCTC_TIMEOUT);

        if (isOutcomeUnknown(result)) {
            log.warn("train.cancel.unknown bookingId={} cancellationId={} kind={}", bookingId, row.getId(), result.kind());
            return pendingCancel(row, bookingId);
        }
        if (result.kind() == IrctcResult.Kind.HTTP_ERROR) {
            log.warn("train.cancel.rejected bookingId={} cancellationId={} http={}", bookingId, row.getId(), result.httpStatus());
            moveQuietly(row.getId(), Set.of(STATUS_PENDING_VERIFICATION), STATUS_CANCEL_REJECTED, null, actor);
            throw new TrainException("IRCTC rejected the cancellation request", HttpStatus.UNPROCESSABLE_ENTITY);
        }
        JsonNode body = result.body();
        if (!"true".equalsIgnoreCase(textOrEmpty(body, "success"))) {
            moveQuietly(row.getId(), Set.of(STATUS_PENDING_VERIFICATION), STATUS_CANCEL_REJECTED, body, actor);
            throw new TrainException(firstNonBlank(text(body, "errorMessage"), "Cancellation failed at IRCTC"));
        }

        String pnr = firstNonBlank(text(body, "pnrNo"), prepared.booking().getPnr());
        JsonNode pnrPassengers = pnr == null ? null : fetchPnrPassengers(pnr);
        CancellationStore.Completed done;
        try {
            done = recordWithRetry(() -> store.completeCancel(row.getId(), body, pnrPassengers, clock.instant(), actor));
        } catch (DataAccessException e) {
            // IRCTC cancelled but we could not save it. The row stays PENDING_VERIFICATION and reconciliation
            // reads the cancellation back from IRCTC, so nothing is lost; tell the user it is being confirmed.
            log.error("train.cancel.record-failed bookingId={} cancellationId={} reason={}", bookingId, row.getId(),
                    e.getClass().getSimpleName());
            return pendingCancel(row, bookingId);
        }
        if (done.newlyDone()) {
            notifyCancelled(done.booking(), done.row());
        }
        return cancelledOutput(done.booking(), done.row(), "Booking cancelled successfully", done.applied());
    }

    private LifecycleOutput alreadyCancelled(TrainBooking booking) {
        JsonNode br = CancellationJson.parse(booking.getBookingResponse());
        JsonNode history = br.path("cancellation_history");
        JsonNode last = history.isArray() && !history.isEmpty() ? history.get(history.size() - 1) : null;
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("bookingId", booking.getId());
        data.put("clientTransactionId", booking.getClientTxnId());
        data.put("irctcBookingStatus", BOOKING_CANCELLED);
        data.put("pnr", booking.getPnr());
        data.put("refundAmount", last == null ? null : Amounts.of(CancellationJson.toBigDecimal(last.get("refundAmount")),
                booking.getTotalAmountCurrency()));
        data.put("cancellationHistory", history.isArray() ? plain(history) : List.of());
        return new LifecycleOutput(true, "Booking already fully cancelled", data);
    }

    private LifecycleOutput cancelledOutput(TrainBooking booking, TrainCancellation row, String message,
                                            CancellationBookingUpdater.Applied applied) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("bookingId", booking.getId());
        data.put("clientTransactionId", booking.getClientTxnId());
        data.put("cancellationId", row.getId());
        data.put("agentCanTxnId", row.getAgentCanTxnId());
        data.put("psgnToken", row.getPsgnToken());
        data.put("irctcBookingStatus", booking.getIrctcBookingStatus());
        data.put("cancellationType", BOOKING_CANCELLED.equalsIgnoreCase(booking.getIrctcBookingStatus()) ? "FULL" : "PARTIAL");
        data.put("pnr", booking.getPnr());
        data.put("refundAmount", Amounts.of(row.getRefundAmount(), row.getRefundAmountCurrency()));
        data.put("cancellationCharges", Amounts.of(row.getCancellationCharges(), row.getCancellationChargesCurrency()));
        if (applied != null) {
            data.put("cancelledPassengers", applied.cancelledCount());
            data.put("totalPassengers", (long) applied.passengerStatuses().size());
            data.put("passengerStatuses", applied.passengerStatuses());
        }
        return new LifecycleOutput(true, message, data);
    }

    private LifecycleOutput pendingCancel(TrainCancellation row, Long bookingId) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("bookingId", bookingId);
        data.put("clientTransactionId", row.getClientTxnId());
        data.put("cancellationId", row.getId());
        data.put("agentCanTxnId", row.getAgentCanTxnId());
        data.put("psgnToken", row.getPsgnToken());
        data.put("status", STATUS_PENDING_VERIFICATION);
        return new LifecycleOutput(false, MSG_PENDING_CANCEL, data);
    }

    private void notifyCancelled(TrainBooking booking, TrainCancellation row) {
        Map<String, String> params = baseParams(booking);
        putIfPresent(params, "refundAmount", row.getRefundAmount());
        putIfPresent(params, "cancellationCharges", row.getCancellationCharges());
        notifySafely(booking, Event.BOOKING_CANCELLED, params);
    }

    // ---- TDR ----

    @Override
    public LifecycleOutput fileTdr(TdrInput input) {
        FileTdrRequest r = input.request();
        return runTdr(input.bookingId(), r, input.userId(),
                () -> store.prepareTdr(input.bookingId(), input.userId(), r.psgnToken(), r.rsnIndex()));
    }

    @Override
    public LifecycleOutput adminFileTdr(AdminTdrInput input) {
        FileTdrRequest r = input.request();
        return runTdr(input.bookingId(), r, input.adminId(),
                () -> store.prepareTdrAsAdmin(input.bookingId(), input.adminId(), r.psgnToken(), r.rsnIndex(), input.reason()));
    }

    /** Shared TDR flow of the owner and admin entry points; they differ only in how the row is reserved. */
    private LifecycleOutput runTdr(Long bookingId, FileTdrRequest r, String actor, Supplier<Prepared> reserve) {
        Prepared prepared;
        try {
            prepared = reserve.get();
        } catch (DataIntegrityViolationException e) {
            throw TrainException.conflict("A TDR request for these passengers is already in progress");
        }
        TrainCancellation row = prepared.row();
        switch (prepared.mode()) {
            case ALREADY_DONE:
                return new LifecycleOutput(true, "TDR already filed", tdrData(prepared.booking(), null));
            case IN_PROGRESS:
                return pendingTdr(prepared.booking(), row);
            default:
                break;
        }

        Map<String, String> params = new LinkedHashMap<>();
        putParam(params, "eftFlag", r.eftFlag());
        putParam(params, "eftAmount", r.eftAmount());
        putParam(params, "eftNumber", r.eftNumber());
        if (r.eftDate() != null) {
            params.put("eftDate", r.eftDate().replaceAll("\\D", ""));
        }
        putParam(params, "remarks", r.remarks());
        String url = irctc.properties().tktBaseUrl() + "/fileTDR/" + encode(prepared.reservationId()) + "/"
                + encode(r.psgnToken()) + "/" + encode(r.rsnIndex());
        IrctcResult result = irctc.getResult(url, params.isEmpty() ? null : params, IRCTC_TIMEOUT);

        if (isOutcomeUnknown(result)) {
            log.warn("train.tdr.unknown bookingId={} rowId={} kind={}", bookingId, row.getId(), result.kind());
            return pendingTdr(prepared.booking(), row);
        }
        Set<String> from = Set.of(STATUS_TDR_PENDING_VERIFICATION);
        if (result.kind() == IrctcResult.Kind.HTTP_ERROR) {
            moveQuietly(row.getId(), from, STATUS_REJECTED, null, actor);
            throw new TrainException("IRCTC rejected the TDR request", HttpStatus.UNPROCESSABLE_ENTITY);
        }
        JsonNode body = result.body();
        if ("false".equalsIgnoreCase(textOrEmpty(body, "updateFlag"))) {
            moveQuietly(row.getId(), from, STATUS_REJECTED, body, actor);
            throw new TrainException(firstNonBlank(text(body, "messageInfo"), text(body, "error"), "TDR filing failed on IRCTC"),
                    HttpStatus.UNPROCESSABLE_ENTITY);
        }
        boolean saved = moveQuietly(row.getId(), from, STATUS_FILED, body, actor);
        if (!saved) {
            log.error("train.tdr.record-failed bookingId={} rowId={}", bookingId, row.getId());
        }
        notifySafely(prepared.booking(), Event.TDR_FILED, baseParams(prepared.booking()));
        return new LifecycleOutput(true, "TDR filed successfully", tdrData(prepared.booking(), body));
    }

    private Map<String, Object> tdrData(TrainBooking booking, JsonNode body) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("bookingId", booking.getId());
        data.put("clientTransactionId", booking.getClientTxnId());
        if (body != null) {
            for (String f : List.of("status", "updateFlag", "errorIndex", "infoFlag", "messageInfo", "serverId", "timeStamp")) {
                data.put(f, plain(body.get(f)));
            }
            data.put("irctcRaw", plain(body));
        }
        return data;
    }

    private LifecycleOutput pendingTdr(TrainBooking booking, TrainCancellation row) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("bookingId", booking.getId());
        data.put("clientTransactionId", booking.getClientTxnId());
        data.put("tdrReference", row.getAgentCanTxnId());
        data.put("status", STATUS_TDR_PENDING_VERIFICATION);
        return new LifecycleOutput(false, MSG_PENDING_TDR, data);
    }

    // ---- boarding point ----

    @Override
    public LifecycleOutput changeBoardingPoint(BoardingInput input) {
        String station = input.request().boardingStation().trim().toUpperCase(Locale.ROOT);
        TrainBooking booking = store.loadOwned(input.bookingId(), input.userId());
        if (booking.getPnr() == null) {
            throw new TrainException("PNR not available for this booking", HttpStatus.UNPROCESSABLE_ENTITY);
        }
        if (!PNR_PATTERN.matcher(booking.getPnr()).matches()) {
            throw new TrainException("Booking PNR is not a valid 10-digit number", HttpStatus.UNPROCESSABLE_ENTITY);
        }
        String url = irctc.properties().tktBaseUrl() + "/changeBoardingPoint/" + booking.getPnr() + "/" + encode(station);
        IrctcResult result = irctc.getResult(url, null, IRCTC_TIMEOUT);

        if (isOutcomeUnknown(result)) {
            log.warn("train.boarding.unknown bookingId={} kind={}", booking.getId(), result.kind());
            return pending(booking, MSG_PENDING_BOARDING);
        }
        if (result.kind() == IrctcResult.Kind.HTTP_ERROR) {
            throw new TrainException("IRCTC rejected the boarding point change", HttpStatus.UNPROCESSABLE_ENTITY);
        }
        JsonNode body = result.body();
        boolean success = "true".equalsIgnoreCase(textOrEmpty(body, "success"))
                || "true".equalsIgnoreCase(textOrEmpty(body, "updateFlag"));
        if (!success) {
            log.warn("train.boarding.not-confirmed bookingId={}", booking.getId());
            throw new TrainException(firstNonBlank(text(body, "error"), text(body, "errorMessage"),
                    "IRCTC did not confirm boarding point change"));
        }
        String newPoint = firstNonBlank(text(body, "newBoardingPoint"), station);
        String oldPoint = firstNonBlank(text(body, "oldBoardingPoint"), booking.getBoardingPoint());
        try {
            recordWithRetry(() -> store.applyBoardingChange(booking.getId(), newPoint, oldPoint, clock.instant(), input.userId()));
        } catch (DataAccessException e) {
            // IRCTC already accepted the change; do not fail the response.
            log.error("train.boarding.record-failed bookingId={} reason={}", booking.getId(), e.getClass().getSimpleName());
        }
        Map<String, String> names = stations.codeToNameMap();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("bookingId", booking.getId());
        data.put("clientTransactionId", booking.getClientTxnId());
        data.put("pnr", booking.getPnr());
        data.put("boardingStation", station);
        data.put("boardingStationName", names.getOrDefault(station, station));
        data.put("irctcRaw", plain(body));
        return new LifecycleOutput(true, "Boarding point changed successfully", data);
    }

    // ---- Vikalp ----

    @Override
    public LifecycleOutput vikalpTrains(BookingInput input) {
        TrainBooking booking = store.loadOwned(input.bookingId(), input.userId());
        String reservationId = requireReservationId(booking, "IRCTC reservation ID not found for this booking");
        IrctcResult result = irctc.getResult(irctc.properties().tktBaseUrl() + "/vikalpTrainList/" + encode(reservationId),
                null, IRCTC_TIMEOUT);
        JsonNode body = requireReadable(result, "IRCTC vikalpTrainList request failed");
        String error = text(body, "errorMessage");
        if (error != null && !error.isEmpty()) {
            throw new TrainException(error);
        }
        return new LifecycleOutput(true, "Vikalp train list fetched successfully",
                CancellationResponseMapper.vikalpTrains(booking.getId(), booking.getClientTxnId(), reservationId, body));
    }

    @Override
    public LifecycleOutput optVikalp(OptVikalpInput input) {
        String token = input.request().token();
        String flag = input.request().specialTrainFlag();
        TrainBooking booking = store.loadOwned(input.bookingId(), input.userId());
        String reservationId = requireReservationId(booking, "IRCTC reservation ID not found for this booking");
        String url = irctc.properties().tktBaseUrl() + "/optVikalp/" + encode(reservationId) + "/" + encode(token) + "/" + encode(flag);
        IrctcResult result = irctc.getResult(url, null, IRCTC_TIMEOUT);

        if (isOutcomeUnknown(result)) {
            log.warn("train.vikalp.unknown bookingId={} kind={}", booking.getId(), result.kind());
            return pending(booking, MSG_PENDING_VIKALP);
        }
        if (result.kind() == IrctcResult.Kind.HTTP_ERROR) {
            throw new TrainException("IRCTC rejected the Vikalp request", HttpStatus.UNPROCESSABLE_ENTITY);
        }
        JsonNode body = result.body();
        boolean success = "true".equalsIgnoreCase(textOrEmpty(body, "success"))
                || "true".equalsIgnoreCase(textOrEmpty(body, "updateFlag"));
        if (!success) {
            throw new TrainException(firstNonBlank(text(body, "errorMessage"), "Failed to opt for Vikalp"));
        }
        try {
            recordWithRetry(() -> store.applyVikalp(booking.getId(), reservationId,
                    new CancellationStore.OptEntry(token, flag, body), clock.instant(), input.userId()));
        } catch (DataAccessException e) {
            log.error("train.vikalp.record-failed bookingId={} reason={}", booking.getId(), e.getClass().getSimpleName());
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("bookingId", booking.getId());
        data.put("clientTransactionId", booking.getClientTxnId());
        data.put("reservationId", reservationId);
        data.put("token", token);
        data.put("specialTrainFlag", flag);
        data.put("updateFlag", plain(body.get("updateFlag")));
        data.put("statusMessage", plain(body.get("statusMessage")));
        data.put("selectedTrainCount", token.split("#").length);
        return new LifecycleOutput(true, "Vikalp opted successfully", data);
    }

    // ---- enquiries ----

    @Override
    public LifecycleOutput tdrDetails(TdrDetailsInput input) {
        TrainBooking booking = store.loadOwned(input.bookingId(), input.userId());
        String reservationId = requireReservationId(booking, "IRCTC transaction/reservation ID not found for this booking");
        if (booking.getIrctcUserLogin() == null) {
            throw new TrainException("IRCTC user login not found for this booking", HttpStatus.UNPROCESSABLE_ENTITY);
        }
        String status = input.currentStatus() == null || input.currentStatus().isBlank() ? "T" : input.currentStatus().trim();
        String url = irctc.properties().tabkhBaseUrl() + "/historySearchByTxnId/" + encode(booking.getIrctcUserLogin()) + "/"
                + encode(reservationId);
        JsonNode body = requireReadable(irctc.getResult(url, Map.of("currentStatus", status), IRCTC_TIMEOUT),
                "IRCTC TDR details request failed");
        return new LifecycleOutput(true, "TDR details fetched successfully", CancellationResponseMapper.tdrDetails(
                booking.getId(), booking.getClientTxnId(), reservationId, booking.getIrctcUserLogin(), body));
    }

    @Override
    public LifecycleOutput refundDetails(RefundDetailsInput input) {
        TrainBooking booking = store.loadOwned(input.bookingId(), input.userId());
        List<TrainCancellation> rows = new ArrayList<>();
        for (TrainCancellation c : store.cancellationsOf(booking.getId())) {
            boolean cancelRow = c.getAgentCanTxnId().startsWith(CANCEL_ID_PREFIX);
            if (cancelRow && !STATUS_PENDING_VERIFICATION.equals(c.getTdrStatus())
                    && !STATUS_CANCEL_REJECTED.equals(c.getTdrStatus())) {
                rows.add(c);
            }
        }
        int index = input.cancellationIndex();
        String agentCanId;
        String cancelledAt;
        if (!rows.isEmpty()) {
            int idx = index < 0 ? rows.size() + index : index;
            if (idx < 0 || idx >= rows.size()) {
                throw new TrainException("cancellationIndex " + index + " is out of range (" + rows.size() + " cancellations found)");
            }
            TrainCancellation row = rows.get(idx);
            agentCanId = row.getAgentCanTxnId();
            cancelledAt = row.getCancelledAt() == null ? null : row.getCancelledAt().toString();
        } else {
            if (booking.getBookingResponse() == null) {
                throw new TrainException("Booking has no IRCTC confirmation");
            }
            JsonNode history = CancellationJson.parse(booking.getBookingResponse()).get("cancellation_history");
            List<JsonNode> entries = CancellationJson.arrayOrSingleton(history);
            if (entries.isEmpty()) {
                throw TrainException.notFound("No cancellation history found for this booking");
            }
            int idx = index < 0 ? entries.size() + index : index;
            if (idx < 0 || idx >= entries.size()) {
                throw new TrainException("cancellationIndex " + index + " is out of range (history has " + entries.size() + " entries)");
            }
            agentCanId = text(entries.get(idx), "agentCanTxnId");
            cancelledAt = text(entries.get(idx), "cancelled_at");
        }
        if (agentCanId == null) {
            throw new TrainException("agentCanTxnId not found for this cancellation", HttpStatus.INTERNAL_SERVER_ERROR);
        }
        String reservationId = requireReservationId(booking, "reservationId not found in booking");
        String url = irctc.properties().tktBaseUrl() + "/refunddetails/" + encode(reservationId);
        JsonNode body = requireReadable(irctc.getResult(url, Map.of("agentCanId", agentCanId), IRCTC_TIMEOUT),
                "IRCTC refund details request failed");
        return new LifecycleOutput(true, "Refund details fetched successfully", CancellationResponseMapper.refundDetails(
                booking.getId(), booking.getClientTxnId(), reservationId, agentCanId, cancelledAt, body));
    }

    // ---- helpers ----

    /** True when it is not known whether IRCTC acted: a timeout, transport failure or an open circuit. */
    static boolean isOutcomeUnknown(IrctcResult result) {
        return result.kind() == IrctcResult.Kind.TIMEOUT || result.kind() == IrctcResult.Kind.TRANSPORT_ERROR
                || result.kind() == IrctcResult.Kind.CIRCUIT_OPEN;
    }

    /** Maps a failed read-only IRCTC call to the right HTTP error; returns the body when it succeeded. */
    private static JsonNode requireReadable(IrctcResult result, String message) {
        if (result.isOk()) {
            return result.body();
        }
        HttpStatus status = switch (result.kind()) {
            case TIMEOUT -> HttpStatus.GATEWAY_TIMEOUT;
            case CIRCUIT_OPEN -> HttpStatus.SERVICE_UNAVAILABLE;
            default -> HttpStatus.BAD_GATEWAY;
        };
        throw new TrainException(message, status);
    }

    private static String requireReservationId(TrainBooking booking, String message) {
        String id = CancellationJson.resolveReservationId(booking, CancellationJson.parse(booking.getBookingResponse()));
        if (id == null) {
            throw new TrainException(message, HttpStatus.UNPROCESSABLE_ENTITY);
        }
        return id;
    }

    private LifecycleOutput pending(TrainBooking booking, String message) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("bookingId", booking.getId());
        data.put("clientTransactionId", booking.getClientTxnId());
        data.put("status", STATUS_PENDING_VERIFICATION);
        return new LifecycleOutput(false, message, data);
    }

    private JsonNode fetchPnrPassengers(String pnr) {
        try {
            IrctcResult result = irctc.getResult(irctc.properties().baseUrl() + IrctcConstants.PATH_PNR_ENQUIRY + encode(pnr), null, PNR_TIMEOUT);
            if (!result.isOk()) {
                return null;
            }
            JsonNode list = result.body().get("passengerList");
            return list != null && list.isArray() ? list : null;
        } catch (RuntimeException e) {
            log.warn("train.cancel.pnr-refresh-failed reason={}", e.getClass().getSimpleName());
            return null;
        }
    }

    /** Runs a short database action, re-running it (it re-reads the row) on an optimistic-lock conflict. */
    private static <T> T recordWithRetry(Supplier<T> action) {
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

    /** Moves a cancellation row to a final state; a database problem is logged and reported as false. */
    private boolean moveQuietly(Long rowId, Set<String> from, String to, JsonNode response, String actor) {
        try {
            return recordWithRetry(() -> store.moveCancellation(rowId, from, to, response, actor));
        } catch (DataAccessException e) {
            log.error("train.cancellation.move-failed rowId={} to={} reason={}", rowId, to, e.getClass().getSimpleName());
            return false;
        }
    }

    private void notifySafely(TrainBooking booking, Event event, Map<String, String> params) {
        try {
            notifier.notifyUser(new Recipient(booking.getUserId(), booking.getContactEmail(), booking.getContactMobile()), event, params);
        } catch (RuntimeException e) {
            log.warn("train.notification.failed event={} reason={}", event, e.getClass().getSimpleName());
        }
    }

    private static Map<String, String> baseParams(TrainBooking b) {
        Map<String, String> params = new LinkedHashMap<>();
        putParam(params, "pnr", b.getPnr());
        putParam(params, "trainNumber", b.getTrainNo());
        putParam(params, "trainName", b.getTrainName());
        putParam(params, "journeyDate", b.getJourneyDate() == null ? null : b.getJourneyDate().toString());
        putParam(params, "fromStation", b.getFromStn());
        putParam(params, "toStation", b.getToStn());
        return params;
    }

    private static void putParam(Map<String, String> params, String key, String value) {
        if (value != null && !value.isBlank()) {
            params.put(key, value);
        }
    }

    private static void putIfPresent(Map<String, String> params, String key, java.math.BigDecimal value) {
        if (value != null) {
            params.put(key, value.toPlainString());
        }
    }

    /** Wall-clock time used for history entries; exposed for tests. */
    Instant now() {
        return clock.instant();
    }
}
