package com.rider.rideservice.service;

import com.rider.rideservice.dto.DisputePage;
import com.rider.rideservice.dto.ResolveDisputeRequest;
import com.rider.rideservice.dto.RideResponse;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.DirectCollection;
import com.rider.rideservice.model.DisputeResolution;
import com.rider.rideservice.model.DisputeStatus;
import com.rider.rideservice.model.PaymentStatus;
import com.rider.rideservice.model.RideConstants;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.repository.TripHistoryRepository;
import com.rider.rideservice.shared.Money;
import com.rider.rideservice.shared.exception.BookingException;
import com.rider.rideservice.websocket.RideEventMessage;
import com.rider.rideservice.websocket.RideEventPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;

/**
 * The ops dispute queue (docs/RIDE_FLOW_FIXES_2026-11.md section 5), behind the service-token
 * {@code /api/v1/internal/admin/rides} API that Rider_AdminAPI fronts with {@code RIDE_DISPUTE_LIST} /
 * {@code RIDE_DISPUTE_UPDATE}. Every read and write is limited to the caller's organization (the {@code X-Tenant-Id} the
 * admin API forwards): another organization's ride is reported as not found.
 * <p>
 * Resolving writes a lifecycle row (actor role ADMIN, the staff member from {@code X-User-Id}), which
 * {@link RideLifecycleLogger} also publishes on the {@code ride-lifecycle} topic: that is this service's domain audit
 * trail for admin actions. The customer is told with RIDE_DISPUTE_RESOLVED.
 * <ul>
 *   <li>ACCEPT keeps the fare.</li>
 *   <li>ADJUST sets {@code finalFare} (required) when the ride is not paid yet; the wallet settlement then charges the
 *       new fare, and a cash ride's driver collects it.</li>
 *   <li>REFUND sets the fare to 0 for a cash or wallet ride that is not paid yet.</li>
 * </ul>
 * For a ride already paid (a captured gateway payment, a settled wallet ride or confirmed cash) ADJUST and REFUND only
 * record the decision and the note ({@code fareApplied=false} in the lifecycle row): this service never moves money, and
 * refunds are out of scope here (they belong to Rider_PaymentService / Rider_WalletService).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RideDisputeService {

    private final RideRequestRepository rideRequestRepository;
    private final TripHistoryRepository tripHistoryRepository;
    private final RideLockService rideLockService;
    private final RideLifecycleLogger lifecycleLogger;
    private final RideEventPublisher eventPublisher;
    private final RideService rideService;
    private final Clock clock;

    /**
     * @param status OPEN (the default when blank), another dispute status, or ALL
     * @throws ResponseStatusException 400 for an unknown status
     */
    public DisputePage list(String status, int page, int size) {
        DisputeStatus filter = parseStatus(status);
        int safePage = Math.max(0, page);
        int safeSize = Math.min(RideDisputeConstants.MAX_PAGE_SIZE, Math.max(1, size));
        Page<RideRequestEntity> rides = rideRequestRepository.findDisputes(filter, PageRequest.of(safePage, safeSize));
        return new DisputePage(rides.getContent().stream().map(RideResponse::from).toList(), rides.getTotalElements(),
                rides.getTotalPages(), safePage, safeSize);
    }

    /**
     * Resolves the ride's OPEN dispute.
     *
     * @param actorUserId the staff member (from {@code X-User-Id}), required
     * @throws ResponseStatusException 400 bad body or missing actor, 404 unknown ride (or another organization's), 409 no
     *         open dispute or concurrent update
     */
    @Transactional
    public RideRequestEntity resolve(String rideId, ResolveDisputeRequest body, String actorUserId) {
        if (actorUserId == null || actorUserId.isBlank()) {
            throw new ResponseStatusException(BAD_REQUEST, RideDisputeConstants.ACTOR_HEADER + " is required");
        }
        if (actorUserId.trim().length() > RideDisputeConstants.ACTOR_MAX_LENGTH) {
            throw new ResponseStatusException(BAD_REQUEST, RideDisputeConstants.ACTOR_HEADER + " is too long");
        }
        if (body == null) {
            throw new ResponseStatusException(BAD_REQUEST, "A body with resolution is required");
        }
        DisputeResolution resolution = DisputeResolution.parse(body.resolution()).orElseThrow(() ->
                new ResponseStatusException(BAD_REQUEST, "resolution must be ACCEPT, ADJUST or REFUND"));
        if (resolution == DisputeResolution.ADJUST && (body.finalFare() == null || body.finalFare().value().signum() < 0)) {
            throw new ResponseStatusException(BAD_REQUEST, "ADJUST needs finalFare (0 or more)");
        }
        String note = body.note() == null ? null : body.note().trim();
        if (note != null && note.length() > RideDisputeConstants.NOTE_MAX_LENGTH) {
            throw new ResponseStatusException(BAD_REQUEST,
                    "note must be at most " + RideDisputeConstants.NOTE_MAX_LENGTH + " characters");
        }
        String actor = actorUserId.trim();

        RideRequestEntity resolved = locked(rideId, () -> {
            RideRequestEntity r = rideRequestRepository.findById(rideId)
                    .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Ride not found"));
            if (r.getDisputeStatus() != DisputeStatus.OPEN) {
                throw new ResponseStatusException(CONFLICT, "This ride has no open dispute");
            }
            BigDecimal previousFare = RideService.amountDue(r);
            BigDecimal newFare = fareFor(resolution, r, Money.valueOf(body.finalFare()));
            boolean fareApplied = newFare != null;
            if (fareApplied) {
                r.setFinalFare(newFare);
            }
            r.setDisputeStatus(resolution.resultingStatus());
            r.setDisputeResolvedAt(clock.instant());
            r.setDisputeResolvedBy(actor);
            r.setDisputeNote(note == null || note.isEmpty() ? null : note);
            RideRequestEntity saved = rideRequestRepository.save(r);
            if (fareApplied) {
                tripHistoryRepository.findByRideId(rideId).ifPresent(h -> {
                    h.setFinalFare(newFare);
                    tripHistoryRepository.save(h);
                });
            }
            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put(RideDisputeConstants.META_RESOLUTION, resolution.name());
            metadata.put(RideDisputeConstants.META_DISPUTE_REASON,
                    r.getDisputeReason() != null ? r.getDisputeReason().name() : null);
            metadata.put(RideDisputeConstants.META_PREVIOUS_FARE, previousFare);
            metadata.put(RideDisputeConstants.META_FINAL_FARE, RideService.amountDue(saved));
            metadata.put(RideDisputeConstants.META_FARE_APPLIED, fareApplied);
            metadata.put(RideDisputeConstants.META_NOTE, saved.getDisputeNote());
            lifecycleLogger.log(rideId, RideDisputeConstants.EVENT_DISPUTE_RESOLVED, r.getStatus(), r.getStatus(),
                    actor, RideConstants.ADMIN_ACTOR_ROLE, metadata, r.getDriverId());
            eventPublisher.publish(RideEventMessage.builder()
                    .event(RideNotificationConstants.EVENT_RIDE_DISPUTE_RESOLVED).rideId(rideId)
                    .status(saved.getStatus() != null ? saved.getStatus().name() : null)
                    .finalFare(saved.money(RideService.amountDue(saved))).disputeStatus(saved.getDisputeStatus().name())
                    .resolution(resolution.name()).build());
            return saved;
        });
        rideService.notifyRide(resolved, RideNotificationConstants.EVENT_RIDE_DISPUTE_RESOLVED, Map.of(
                RideNotificationConstants.VAR_RESOLUTION, resolution.name(),
                RideNotificationConstants.VAR_FINAL_FARE, RideService.plain(RideService.amountDue(resolved))),
                RideNotificationConstants.CHANNELS_PUSH_IN_APP);
        log.info("Ride {} dispute resolved {} by {}", rideId, resolution, actor);
        return resolved;
    }

    /**
     * The fare the resolution sets, or null when it changes none: ACCEPT never does; ADJUST and REFUND only while the
     * ride is not paid (REFUND only for cash, UPI-to-driver and wallet rides, the ones this service settles).
     */
    static BigDecimal fareFor(DisputeResolution resolution, RideRequestEntity ride, BigDecimal requested) {
        boolean paid = ride.getPaymentStatus() == PaymentStatus.COMPLETED;
        return switch (resolution) {
            case ACCEPT -> null;
            case ADJUST -> paid ? null : Money.scale(requested);
            case REFUND -> paid || !settledHere(ride) ? null : Money.scale(BigDecimal.ZERO);
        };
    }

    private static boolean settledHere(RideRequestEntity ride) {
        String method = ride.getPaymentMethod();
        return DirectCollection.isDirect(method) || RideConstants.PAYMENT_METHOD_WALLET.equalsIgnoreCase(method);
    }

    static DisputeStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return DisputeStatus.OPEN;
        }
        String value = status.trim().toUpperCase(Locale.ROOT);
        if (RideDisputeConstants.STATUS_ALL.equals(value)) {
            return null;
        }
        try {
            return DisputeStatus.valueOf(value);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(BAD_REQUEST,
                    "status must be OPEN, RESOLVED_ACCEPTED, RESOLVED_ADJUSTED, RESOLVED_REFUNDED or ALL");
        }
    }

    /** Lock contention (RideLockService's BookingException) surfaces as 409, safe to retry. */
    private <T> T locked(String rideId, java.util.function.Supplier<T> action) {
        try {
            return rideLockService.withLock(rideId, action);
        } catch (BookingException e) {
            throw new ResponseStatusException(CONFLICT, e.getMessage());
        }
    }
}
