package com.railcab.train.cancellation;

import com.railcab.train.cancellation.persistence.TrainCancellationCurrencies;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.booking.repository.TrainBookingRepository;
import com.railcab.train.cancellation.persistence.TrainCancellation;
import com.railcab.train.cancellation.repository.TrainCancellationRepository;
import com.railcab.train.common.TrainException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static com.railcab.train.cancellation.CancellationJson.firstNonBlank;
import static com.railcab.train.cancellation.CancellationJson.text;
import static com.railcab.train.cancellation.CancellationConstants.*;

/**
 * Database side of the servicing flows. Every method is one short transaction; none of them talks to
 * IRCTC. The service calls IRCTC between two of these methods, so an HTTP call is never inside a
 * transaction. {@link org.springframework.dao.OptimisticLockingFailureException} from a concurrent update
 * propagates to the caller, which re-reads and re-decides (see {@link TrainCancellationService}).
 */
@Service
public class CancellationStore {

    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;
    /** Rows in these states mean a cancel for the same passengers is settled or being handled. */
    private static final Set<String> CANCEL_DONE_STATES =
            Set.of(STATUS_PENDING, STATUS_FILED, STATUS_REJECTED, "REFUND_PROCESSED");
    /** States from which a confirmed IRCTC cancellation may still be recorded. */
    private static final Set<String> CANCEL_SETTLEABLE_STATES =
            Set.of(STATUS_PENDING_VERIFICATION, STATUS_CANCEL_REJECTED, STATUS_MANUAL_REVIEW);

    private final TrainBookingRepository bookings;
    private final TrainCancellationRepository cancellations;

    /**
     * Creates the store.
     *
     * @param bookings      booking port
     * @param cancellations cancellation port
     */
    public CancellationStore(TrainBookingRepository bookings, TrainCancellationRepository cancellations) {
        this.bookings = bookings;
        this.cancellations = cancellations;
    }

    /** How a prepared servicing request should continue. */
    public enum Mode {
        /** Call IRCTC now. */
        PROCEED,
        /** The booking is already fully cancelled. */
        ALREADY_CANCELLED,
        /** The same request is being confirmed with IRCTC. */
        IN_PROGRESS,
        /** The same request was already completed. */
        ALREADY_DONE
    }

    /**
     * Outcome of reserving a cancellation or TDR request.
     *
     * @param mode          how to continue
     * @param booking       the booking as read
     * @param row           the cancellation row (new, or the existing one for the non-PROCEED modes); may be null
     * @param reservationId IRCTC reservation id (PROCEED only)
     */
    public record Prepared(Mode mode, TrainBooking booking, TrainCancellation row, String reservationId) {
    }

    /**
     * Result of recording a confirmed cancellation.
     *
     * @param booking   the booking after the update
     * @param row       the cancellation row after the update
     * @param applied   the applied update, or null when the row was already settled
     * @param newlyDone true when this call performed the settlement
     */
    public record Completed(TrainBooking booking, TrainCancellation row, CancellationBookingUpdater.Applied applied,
                            boolean newlyDone) {
    }

    /**
     * Loads a booking owned by the caller.
     *
     * @throws TrainException 404 when it does not exist or belongs to someone else
     */
    @Transactional(readOnly = true)
    public TrainBooking loadOwned(Long bookingId, String userId) {
        return bookings.findById(bookingId)
                .filter(b -> userId != null && userId.equals(b.getUserId()))
                .orElseThrow(() -> TrainException.notFound("Booking not found"));
    }

    /**
     * Loads a booking by id regardless of its owner, for admin-initiated actions. The caller must already be
     * authorised by the gateway privilege.
     *
     * @throws TrainException 404 when it does not exist
     */
    @Transactional(readOnly = true)
    public TrainBooking loadAny(Long bookingId) {
        return bookings.findById(bookingId).orElseThrow(() -> TrainException.notFound("Booking not found"));
    }

    /**
     * Loads a booking owned by the caller by its client transaction id.
     *
     * @throws TrainException 404 when it does not exist or belongs to someone else
     */
    @Transactional(readOnly = true)
    public TrainBooking loadOwnedByClientTxnId(String clientTxnId, String userId) {
        return bookings.findByClientTxnIdAndUserId(clientTxnId, userId)
                .orElseThrow(() -> TrainException.notFound("Booking not found"));
    }

    /** A booking by id regardless of owner, for system jobs (never for a user-facing lookup). */
    @Transactional(readOnly = true)
    public Optional<TrainBooking> findBooking(Long bookingId) {
        return bookings.findById(bookingId);
    }

    /** The cancellations of a booking, oldest first. */
    @Transactional(readOnly = true)
    public List<TrainCancellation> cancellationsOf(Long bookingId) {
        return cancellations.findByBookingId(bookingId);
    }

    /** The cancellation row with the agent id, if any. */
    @Transactional(readOnly = true)
    public Optional<TrainCancellation> findByAgentCanTxnId(String agentCanTxnId) {
        return cancellations.findByAgentCanTxnId(agentCanTxnId);
    }

    /**
     * Validates a cancel request and reserves it by inserting a {@code PENDING_VERIFICATION} row with the
     * agent cancellation id BEFORE IRCTC is called. The id is derived from (booking, token, number of
     * earlier cancellations), so a retry of the same request finds the same row instead of cancelling
     * twice, and two concurrent requests collide on the unique {@code agent_can_txn_id} constraint
     * (surfacing as {@link org.springframework.dao.DataIntegrityViolationException}).
     *
     * @throws TrainException 404/400 when the booking is not found, not cancellable or the token is invalid
     */
    @Transactional
    public Prepared prepareCancel(Long bookingId, String userId, String psgnToken) {
        return reserveCancel(loadOwned(bookingId, userId), userId, psgnToken, null);
    }

    /**
     * Same as {@link #prepareCancel} but for an admin cancelling on a customer's behalf: the booking is loaded
     * by id (no owner check), the acting admin id is recorded as the row's creator and the reason is stored
     * on the cancellation row.
     *
     * @param adminId the acting admin's UAM id
     * @param reason  why the admin cancelled
     */
    @Transactional
    public Prepared prepareCancelAsAdmin(Long bookingId, String adminId, String psgnToken, String reason) {
        return reserveCancel(loadAny(bookingId), adminId, psgnToken, reason);
    }

    private Prepared reserveCancel(TrainBooking booking, String userId, String psgnToken, String reason) {
        Long bookingId = booking.getId();
        if (booking.getBookingResponse() == null) {
            throw new TrainException("Booking has no IRCTC confirmation yet; cannot cancel");
        }
        JsonNode br = CancellationJson.parse(booking.getBookingResponse());
        if (BOOKING_CANCELLED.equalsIgnoreCase(booking.getIrctcBookingStatus())) {
            return new Prepared(Mode.ALREADY_CANCELLED, booking, null, null);
        }
        List<TrainCancellation> existing = cancellations.findByBookingId(bookingId);
        for (TrainCancellation c : existing) {
            if (!c.getAgentCanTxnId().startsWith(CANCEL_ID_PREFIX) || !psgnToken.equals(c.getPsgnToken())) {
                continue;
            }
            if (STATUS_PENDING_VERIFICATION.equals(c.getTdrStatus()) || STATUS_MANUAL_REVIEW.equals(c.getTdrStatus())) {
                return new Prepared(Mode.IN_PROGRESS, booking, c, null);
            }
            if (CANCEL_DONE_STATES.contains(c.getTdrStatus())) {
                return new Prepared(Mode.ALREADY_DONE, booking, c, null);
            }
        }

        JsonNode passengers = CancellationJson.passengers(br);
        if (passengers != null) {
            List<Integer> already = new java.util.ArrayList<>();
            for (int i = 0; i < psgnToken.length(); i++) {
                if (psgnToken.charAt(i) == 'Y' && i < passengers.size() && "CAN".equals(text(passengers.get(i), "currentStatus"))) {
                    already.add(i + 1);
                }
            }
            if (!already.isEmpty()) {
                throw new TrainException("Passenger(s) at position(s) "
                        + already.stream().map(String::valueOf).collect(Collectors.joining(", ")) + " are already cancelled");
            }
        }
        String reservationId = CancellationJson.resolveReservationId(booking, br);
        if (reservationId == null) {
            throw new TrainException("reservationId not found in booking; cannot cancel");
        }

        TrainCancellation row = new TrainCancellation();
        row.setTenantId(booking.getTenantId());
        row.setBookingId(bookingId);
        row.setClientTxnId(booking.getClientTxnId());
        row.setAgentCanTxnId(derivedId(CANCEL_ID_PREFIX, bookingId + ":" + psgnToken + ":" + existing.size()));
        row.setPsgnToken(psgnToken);
        row.setTdrStatus(STATUS_PENDING_VERIFICATION);
        row.setCancelReason(reason);
        row.setCreatedBy(userId);
        row.setUpdatedBy(userId);
        return new Prepared(Mode.PROCEED, booking, cancellations.save(row), reservationId);
    }

    /**
     * Finds the in-flight cancel for the passengers, used after losing the race to reserve one.
     */
    @Transactional(readOnly = true)
    public Optional<TrainCancellation> findInFlightCancel(Long bookingId, String psgnToken) {
        return cancellations.findByBookingId(bookingId).stream()
                .filter(c -> c.getAgentCanTxnId().startsWith(CANCEL_ID_PREFIX) && psgnToken.equals(c.getPsgnToken()))
                .filter(c -> STATUS_PENDING_VERIFICATION.equals(c.getTdrStatus()))
                .findFirst();
    }

    /**
     * Records a cancellation IRCTC confirmed: updates the booking (passenger statuses, history, status) and
     * the cancellation row (amounts, response, state {@code PENDING}) together. Idempotent: a row that is
     * already settled is returned unchanged.
     *
     * @param cancellationId the reserved row
     * @param irctcResp      IRCTC's cancel response (or one rebuilt from refund details)
     * @param pnrPassengers  fresh PNR passenger list, or null
     * @param now            time of the cancellation
     * @param actor          who is recording it (user id or {@code system})
     */
    @Transactional
    public Completed completeCancel(Long cancellationId, JsonNode irctcResp, JsonNode pnrPassengers, Instant now, String actor) {
        TrainCancellation row = cancellations.findById(cancellationId)
                .orElseThrow(() -> TrainException.notFound("Cancellation not found"));
        TrainBooking booking = bookings.findById(row.getBookingId())
                .orElseThrow(() -> TrainException.notFound("Booking not found"));
        if (!CANCEL_SETTLEABLE_STATES.contains(row.getTdrStatus())) {
            return new Completed(booking, row, null, false);
        }
        JsonNode br0 = CancellationJson.parse(booking.getBookingResponse());
        String reservationId = CancellationJson.resolveReservationId(booking, br0);
        CancellationBookingUpdater.Applied applied = CancellationBookingUpdater.apply(br0, row.getPsgnToken(), irctcResp,
                pnrPassengers, row.getAgentCanTxnId(), reservationId, now, booking.getIrctcBookingStatus());

        booking.setIrctcBookingStatus(applied.newStatus());
        booking.setPnr(firstNonBlank(text(irctcResp, "pnrNo"), booking.getPnr()));
        booking.setBookingResponse(applied.updatedResponse().toString());
        booking.setUpdatedBy(actor);
        TrainBooking savedBooking = bookings.saveAndFlush(booking);

        row.setRefundAmount(CancellationJson.toBigDecimal(irctcResp.get("refundAmount")));
        row.setCancellationCharges(CancellationJson.toBigDecimal(irctcResp.get("cancellationCharges")));
        TrainCancellationCurrencies.fill(row, booking.getTotalAmountCurrency());   // the booking's currency, when it has one
        row.setIrctcResponse(irctcResp.toString());
        row.setTdrStatus(STATUS_PENDING);
        row.setUpdatedBy(actor);
        TrainCancellation savedRow = cancellations.save(row);
        return new Completed(savedBooking, savedRow, applied, true);
    }

    /**
     * Moves a cancellation row out of {@code PENDING_VERIFICATION} (or the TDR equivalent) into a final
     * state, only if it is still in {@code expectedFrom}.
     *
     * @return true when the row was changed
     */
    @Transactional
    public boolean moveCancellation(Long cancellationId, Set<String> expectedFrom, String newStatus, JsonNode response, String actor) {
        TrainCancellation row = cancellations.findById(cancellationId).orElse(null);
        if (row == null || !expectedFrom.contains(row.getTdrStatus())) {
            return false;
        }
        row.setTdrStatus(newStatus);
        if (response != null) {
            row.setIrctcResponse(response.toString());
        }
        row.setUpdatedBy(actor);
        cancellations.save(row);
        return true;
    }

    /**
     * Validates a TDR request and reserves it as a row in {@code train_cancellations} (state
     * {@code TDR_PENDING_VERIFICATION}) before IRCTC is called. The id is derived from (booking, token,
     * reason), so a retry never files twice: a filed row answers {@code ALREADY_DONE}, a row being
     * confirmed answers {@code IN_PROGRESS}, and a rejected row is re-armed.
     */
    @Transactional
    public Prepared prepareTdr(Long bookingId, String userId, String psgnToken, String rsnIndex) {
        return reserveTdr(loadOwned(bookingId, userId), userId, psgnToken, rsnIndex, null);
    }

    /**
     * Same as {@link #prepareTdr} but for an admin filing on a customer's behalf (booking loaded by id, no
     * owner check; the admin id and the reason are recorded on the row).
     */
    @Transactional
    public Prepared prepareTdrAsAdmin(Long bookingId, String adminId, String psgnToken, String rsnIndex, String reason) {
        return reserveTdr(loadAny(bookingId), adminId, psgnToken, rsnIndex, reason);
    }

    private Prepared reserveTdr(TrainBooking booking, String userId, String psgnToken, String rsnIndex, String reason) {
        Long bookingId = booking.getId();
        String reservationId = booking.getReservationId();
        if (reservationId == null) {
            reservationId = CancellationJson.resolveReservationId(booking, CancellationJson.parse(booking.getBookingResponse()));
        }
        if (reservationId == null) {
            throw new TrainException("IRCTC reservation ID not found for this booking", HttpStatus.UNPROCESSABLE_ENTITY);
        }
        String agentId = derivedId(TDR_ID_PREFIX, bookingId + ":" + psgnToken + ":" + rsnIndex);
        Optional<TrainCancellation> found = cancellations.findByAgentCanTxnId(agentId);
        if (found.isPresent()) {
            TrainCancellation row = found.get();
            switch (row.getTdrStatus()) {
                case STATUS_FILED:
                    return new Prepared(Mode.ALREADY_DONE, booking, row, reservationId);
                case STATUS_TDR_PENDING_VERIFICATION:
                case STATUS_MANUAL_REVIEW:
                    return new Prepared(Mode.IN_PROGRESS, booking, row, reservationId);
                default:
                    row.setTdrStatus(STATUS_TDR_PENDING_VERIFICATION);
                    row.setTdrReasonIndex(rsnIndex);
                    if (reason != null) {
                        row.setCancelReason(reason);
                    }
                    row.setUpdatedBy(userId);
                    return new Prepared(Mode.PROCEED, booking, cancellations.save(row), reservationId);
            }
        }
        TrainCancellation row = new TrainCancellation();
        row.setTenantId(booking.getTenantId());
        row.setBookingId(bookingId);
        row.setClientTxnId(booking.getClientTxnId());
        row.setAgentCanTxnId(agentId);
        row.setPsgnToken(psgnToken);
        row.setTdrStatus(STATUS_TDR_PENDING_VERIFICATION);
        row.setTdrReasonIndex(rsnIndex);
        row.setCancelReason(reason);
        row.setCreatedBy(userId);
        row.setUpdatedBy(userId);
        return new Prepared(Mode.PROCEED, booking, cancellations.save(row), reservationId);
    }

    /**
     * Records the new boarding point and a history entry after IRCTC accepted the change.
     *
     * @return the updated booking
     */
    @Transactional
    public TrainBooking applyBoardingChange(Long bookingId, String newPoint, String oldPoint, Instant now, String actor) {
        TrainBooking booking = bookings.findById(bookingId).orElseThrow(() -> TrainException.notFound("Booking not found"));
        JsonNode br0 = CancellationJson.parse(booking.getBookingResponse());
        ObjectNode updated = br0.isObject() ? ((ObjectNode) br0).deepCopy() : NODES.objectNode();
        ArrayNode changes = updated.has("boarding_changes") && updated.get("boarding_changes").isArray()
                ? ((ArrayNode) updated.get("boarding_changes")).deepCopy() : NODES.arrayNode();
        ObjectNode entry = NODES.objectNode();
        entry.put("changed_at", now.toString());
        entry.put("old", oldPoint);
        entry.put("new", newPoint);
        changes.add(entry);
        updated.set("boarding_changes", changes);
        booking.setBoardingPoint(newPoint);
        booking.setBookingResponse(updated.toString());
        booking.setUpdatedBy(actor);
        return bookings.saveAndFlush(booking);
    }

    /**
     * Records a Vikalp selection IRCTC accepted. The booking becomes {@code VIKALP_OPTED} unless it was
     * cancelled in the meantime (re-decided on every attempt against the fresh row).
     *
     * @return the updated booking
     */
    @Transactional
    public TrainBooking applyVikalp(Long bookingId, String reservationId, OptEntry entry, Instant now, String actor) {
        TrainBooking booking = bookings.findById(bookingId).orElseThrow(() -> TrainException.notFound("Booking not found"));
        JsonNode br0 = CancellationJson.parse(booking.getBookingResponse());
        ObjectNode updated = br0.isObject() ? ((ObjectNode) br0).deepCopy() : NODES.objectNode();
        ArrayNode selections = updated.has("vikalp_selections") && updated.get("vikalp_selections").isArray()
                ? ((ArrayNode) updated.get("vikalp_selections")).deepCopy() : NODES.arrayNode();
        ObjectNode node = NODES.objectNode();
        node.put("opted_at", now.toString());
        node.put("reservationId", reservationId);
        node.put("token", entry.token());
        node.put("specialTrainFlag", entry.specialTrainFlag());
        ArrayNode indices = NODES.arrayNode();
        for (String idx : entry.token().split("#")) {
            indices.add(idx);
        }
        node.set("selectedTrainIndices", indices);
        ObjectNode response = NODES.objectNode();
        response.set("success", CancellationJson.nullSafe(entry.irctcResponse().get("success")));
        response.set("updateFlag", CancellationJson.nullSafe(entry.irctcResponse().get("updateFlag")));
        response.set("statusMessage", CancellationJson.nullSafe(entry.irctcResponse().get("statusMessage")));
        node.set("response", response);
        selections.add(node);
        updated.set("vikalp_selections", selections);
        String current = booking.getIrctcBookingStatus() == null ? "" : booking.getIrctcBookingStatus().toUpperCase(Locale.ROOT);
        if (!BOOKING_CANCELLED.equals(current) && !BOOKING_PARTIALLY_CANCELLED.equals(current)) {
            booking.setIrctcBookingStatus(BOOKING_VIKALP_OPTED);
        }
        booking.setBookingResponse(updated.toString());
        booking.setUpdatedBy(actor);
        return bookings.saveAndFlush(booking);
    }

    /**
     * A Vikalp selection to record.
     *
     * @param token           indices joined by {@code #}
     * @param specialTrainFlag 0 or 1
     * @param irctcResponse   IRCTC's answer
     */
    public record OptEntry(String token, String specialTrainFlag, JsonNode irctcResponse) {
    }

    /** Derives a stable id: prefix plus the first hex characters of the SHA-256 of the seed. */
    static String derivedId(String prefix, String seed) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(seed.getBytes(StandardCharsets.UTF_8));
            return prefix + HexFormat.of().formatHex(digest).substring(0, DERIVED_ID_HEX_LENGTH).toUpperCase(Locale.ROOT);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
