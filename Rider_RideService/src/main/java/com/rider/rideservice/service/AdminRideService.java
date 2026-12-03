package com.rider.rideservice.service;

import com.rider.rideservice.dto.AdminRideRequests;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.PaymentStatus;
import com.rider.rideservice.model.RideConstants;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.shared.Money;
import java.math.BigDecimal;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.repository.TripHistoryRepository;
import com.rider.rideservice.shared.exception.BookingException;
import com.rider.rideservice.websocket.RideEventPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;

/**
 * Operator (admin-panel) overrides on the PostgreSQL ride record, exposed via
 * {@code InternalAdminRideController} to Rider_AdminAPI only (ROLE_SERVICE).
 * <p>
 * These deliberately bypass {@link com.rider.rideservice.statemachine.RideStateMachine} — an
 * operator override is by definition a transition the normal lifecycle does not allow — so each
 * operation guards its own allowed source statuses (409 otherwise). Side effects mirror the
 * regular flows in {@link RideService}: same per-ride Redis lock, same WebSocket event names,
 * same NMS notifications, and a lifecycle audit row (actorRole {@code ADMIN}) which
 * {@link RideLifecycleLogger} also fans out to the {@code ride-lifecycle} Kafka topic.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AdminRideService {

    static final Set<RideStatus> CANCEL_REJECTED = EnumSet.of(
            RideStatus.CANCELLED, RideStatus.CLOSED, RideStatus.RIDE_COMPLETED,
            RideStatus.PAYMENT_COMPLETED, RideStatus.EXPIRED, RideStatus.NO_DRIVER);

    /** Pre-trip statuses a driver may be (re)assigned from. SCHEDULED is excluded: it must activate first. */
    static final Set<RideStatus> REASSIGN_ALLOWED = EnumSet.of(
            RideStatus.CREATED, RideStatus.SEARCHING, RideStatus.DRIVER_ASSIGNED,
            RideStatus.DRIVER_ACCEPTED, RideStatus.DRIVER_ARRIVING, RideStatus.DRIVER_AT_PICKUP);

    static final Set<RideStatus> COMPLETED_STATUSES = EnumSet.of(
            RideStatus.RIDE_COMPLETED, RideStatus.PAYMENT_PENDING, RideStatus.PAYMENT_COMPLETED,
            RideStatus.CLOSED, RideStatus.PAYMENT_FAILED);

    static final Set<RideStatus> FORCE_COMPLETE_REJECTED;
    static {
        EnumSet<RideStatus> rejected = EnumSet.of(RideStatus.CANCELLED, RideStatus.EXPIRED, RideStatus.NO_DRIVER);
        rejected.addAll(COMPLETED_STATUSES);
        FORCE_COMPLETE_REJECTED = rejected;
    }

    private final RideRequestRepository rideRequestRepository;
    private final TripHistoryRepository tripHistoryRepository;
    private final RideLifecycleLogger lifecycleLogger;
    private final RideLockService rideLockService;
    private final RideEventPublisher eventPublisher;
    private final RideService rideService;

    // ── Cancel ────────────────────────────────────────────────────────────────

    @Transactional
    public RideRequestEntity cancel(String rideId, AdminRideRequests.Cancel req) {
        String reason = hasText(req.reason()) ? req.reason().trim() : "Cancelled by admin";
        RideRequestEntity ride = locked(rideId, () -> {
            RideRequestEntity r = find(rideId);
            RideStatus from = r.getStatus();
            if (CANCEL_REJECTED.contains(from)) {
                throw conflict("Ride cannot be cancelled from status " + from);
            }
            r.setStatus(RideStatus.CANCELLED);
            r.setCancellationReason(reason);
            r.setCancelledBy(RideConstants.CANCELLED_BY_ADMIN);
            if (r.getCancellationFee() == null) r.setCancellationFee(BigDecimal.ZERO.setScale(Money.SCALE));
            RideRequestEntity saved = rideRequestRepository.save(r);
            lifecycleLogger.log(rideId, "ADMIN_CANCELLED", from, RideStatus.CANCELLED,
                    req.adminUserId(), RideConstants.ADMIN_ACTOR_ROLE, metadata("reason", reason), r.getDriverId());
            eventPublisher.publish(rideId, "RIDE_CANCELLED", RideStatus.CANCELLED.name(), reason, null);
            return saved;
        });
        rideService.notifyRide(ride, "BOOKING_CANCELLED", Map.of("reason", reason));
        return ride;
    }

    // ── Reassign ──────────────────────────────────────────────────────────────

    /**
     * Mirrors {@link RideService#assignDriver}'s side effects (fresh OTP, WS DRIVER_ASSIGNED,
     * NMS DRIVER_ASSIGNED) but accepts any pre-trip status, not only SEARCHING.
     */
    @Transactional
    public RideRequestEntity reassign(String rideId, AdminRideRequests.Reassign req) {
        if (!hasText(req.driverId())) throw new ResponseStatusException(BAD_REQUEST, "driverId is required");
        String driverId = req.driverId().trim();
        RideRequestEntity ride = locked(rideId, () -> {
            RideRequestEntity r = find(rideId);
            RideStatus from = r.getStatus();
            if (!REASSIGN_ALLOWED.contains(from)) {
                throw conflict("Ride cannot be reassigned from status " + from);
            }
            String previousDriverId = r.getDriverId();
            if (!driverId.equals(previousDriverId)) {
                // the previous driver's long-pickup fee does not carry over to a driver chosen by an admin
                LongPickupFees.apply(r, null);
            }
            // a reassigned ride starts over before pickup: no arrival, so no waiting time is carried over
            WaitingCharges.reset(r);
            r.setDriverNearbyNotifiedAt(null); // the new driver's approach gets its own "driver nearby" alert
            r.setDriverId(driverId);
            r.setStatus(RideStatus.DRIVER_ASSIGNED);
            r.setOtp(rideService.generateOtp());
            r.setOtpVerified(false);
            RideRequestEntity saved = rideRequestRepository.save(r);
            lifecycleLogger.log(rideId, "ADMIN_REASSIGNED", from, RideStatus.DRIVER_ASSIGNED,
                    req.adminUserId(), RideConstants.ADMIN_ACTOR_ROLE,
                    metadata("reason", req.reason(), "previousDriverId", previousDriverId, "driverId", driverId));
            eventPublisher.publish(rideId, "DRIVER_ASSIGNED", RideStatus.DRIVER_ASSIGNED.name());
            return saved;
        });
        rideService.notifyRide(ride, "DRIVER_ASSIGNED", Map.of("driverId", driverId));
        return ride;
    }

    // ── Fare override ─────────────────────────────────────────────────────────

    @Transactional
    public RideRequestEntity overrideFare(String rideId, AdminRideRequests.OverrideFare req) {
        BigDecimal amount = Money.valueOf(req.amount());
        if (amount == null || amount.signum() < 0) {
            throw new ResponseStatusException(BAD_REQUEST, "amount is required and must be >= 0");
        }
        return locked(rideId, () -> {
            RideRequestEntity r = find(rideId);
            RideStatus status = r.getStatus();
            if (!COMPLETED_STATUSES.contains(status)) {
                throw conflict("Fare can only be overridden on a completed ride (current status " + status + ")");
            }
            BigDecimal previousFare = r.getFinalFare();
            r.setFinalFare(Money.scale(amount));
            RideRequestEntity saved = rideRequestRepository.save(r);
            tripHistoryRepository.findByRideId(rideId).ifPresent(h -> {
                h.setFinalFare(Money.scale(amount));
                tripHistoryRepository.save(h);
            });
            lifecycleLogger.log(rideId, "ADMIN_FARE_OVERRIDDEN", status, status,
                    req.adminUserId(), RideConstants.ADMIN_ACTOR_ROLE,
                    metadata("reason", req.reason(), "previousFare", previousFare, "newFare", amount));
            return saved;
        });
    }

    // ── Cancellation-fee override ─────────────────────────────────────────────

    /** Changes the cancellation fee of a cancelled ride (waive with 0); every other status is rejected. */
    @Transactional
    public RideRequestEntity overrideCancellationFee(String rideId, AdminRideRequests.OverrideCancellationFee req) {
        BigDecimal amount = Money.valueOf(req.amount());
        if (amount == null || amount.signum() < 0) {
            throw new ResponseStatusException(BAD_REQUEST, "amount is required and must be >= 0");
        }
        return locked(rideId, () -> {
            RideRequestEntity r = find(rideId);
            RideStatus status = r.getStatus();
            if (status != RideStatus.CANCELLED) {
                throw conflict("Cancellation fee can only be overridden on a cancelled ride (current status " + status + ")");
            }
            BigDecimal previousFee = r.getCancellationFee();
            r.setCancellationFee(Money.scale(amount));
            RideRequestEntity saved = rideRequestRepository.save(r);
            lifecycleLogger.log(rideId, "ADMIN_CANCELLATION_FEE_OVERRIDDEN", status, status,
                    req.adminUserId(), RideConstants.ADMIN_ACTOR_ROLE,
                    metadata("reason", req.reason(), "previousFee", previousFee, "newFee", amount));
            return saved;
        });
    }

    // ── Force complete ────────────────────────────────────────────────────────

    /** Leaves the ride in RIDE_COMPLETED (does NOT auto-advance to PAYMENT_PENDING like the driver flow). */
    @Transactional
    public RideRequestEntity forceComplete(String rideId, AdminRideRequests.ForceComplete req) {
        BigDecimal requested = Money.valueOf(req.finalFare());
        if (requested != null && requested.signum() < 0) {
            throw new ResponseStatusException(BAD_REQUEST, "finalFare must be >= 0");
        }
        RideRequestEntity ride = locked(rideId, () -> {
            RideRequestEntity r = find(rideId);
            RideStatus from = r.getStatus();
            if (FORCE_COMPLETE_REJECTED.contains(from)) {
                throw conflict("Ride cannot be force-completed from status " + from);
            }
            BigDecimal previousFare = r.getFinalFare();
            BigDecimal fare = requested != null ? requested
                    : (r.getFinalFare() != null ? r.getFinalFare() : r.getEstimatedFare());
            r.setFinalFare(Money.scale(fare));
            r.setStatus(RideStatus.RIDE_COMPLETED);
            RideRequestEntity saved = rideRequestRepository.save(r);
            lifecycleLogger.log(rideId, "ADMIN_FORCE_COMPLETED", from, RideStatus.RIDE_COMPLETED,
                    req.adminUserId(), RideConstants.ADMIN_ACTOR_ROLE,
                    metadata("reason", req.reason(), "previousFare", previousFare, "finalFare", fare), r.getDriverId());
            eventPublisher.publish(rideId, "RIDE_COMPLETED", RideStatus.RIDE_COMPLETED.name(), null, saved.money(fare));
            return saved;
        });
        rideService.notifyRide(ride, "RIDE_COMPLETED", ride.getFinalFare() != null
                ? Map.of("finalFare", ride.getFinalFare().toPlainString()) : Map.of());
        rideService.syncTripHistory(ride);
        return ride;
    }

    // ── Payment status ────────────────────────────────────────────────────────

    /** Sets payment fields only — ride status is left unchanged. */
    @Transactional
    public RideRequestEntity updatePaymentStatus(String rideId, AdminRideRequests.PaymentStatusUpdate req) {
        PaymentStatus target = parsePaymentStatus(req.paymentStatus());
        return locked(rideId, () -> {
            RideRequestEntity r = find(rideId);
            PaymentStatus previous = r.getPaymentStatus();
            String previousMethod = r.getPaymentMethod();
            r.setPaymentStatus(target);
            if (hasText(req.paymentMethod())) r.setPaymentMethod(req.paymentMethod().trim());
            RideRequestEntity saved = rideRequestRepository.save(r);
            lifecycleLogger.log(rideId, "ADMIN_PAYMENT_STATUS_UPDATED", r.getStatus(), r.getStatus(),
                    req.adminUserId(), RideConstants.ADMIN_ACTOR_ROLE,
                    metadata("reason", req.reason(),
                            "previousPaymentStatus", previous != null ? previous.name() : null,
                            "paymentStatus", target.name(),
                            "previousPaymentMethod", previousMethod,
                            "paymentMethod", saved.getPaymentMethod()));
            return saved;
        });
    }

    /** SUCCESS/COMPLETED -> COMPLETED, FAILED -> FAILED, PENDING -> PENDING (case-insensitive); else 400. */
    static PaymentStatus parsePaymentStatus(String value) {
        if (!hasText(value)) throw new ResponseStatusException(BAD_REQUEST, "paymentStatus is required");
        return switch (value.trim().toUpperCase(Locale.ROOT)) {
            case "SUCCESS", "COMPLETED" -> PaymentStatus.COMPLETED;
            case "FAILED" -> PaymentStatus.FAILED;
            case "PENDING" -> PaymentStatus.PENDING;
            default -> throw new ResponseStatusException(BAD_REQUEST,
                    "Unsupported paymentStatus '" + value + "' (expected SUCCESS, COMPLETED, FAILED or PENDING)");
        };
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private RideRequestEntity find(String rideId) {
        return rideRequestRepository.findById(rideId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Ride not found"));
    }

    /** Lock contention (RideLockService's BookingException) surfaces as 409 — safe to retry. */
    private <T> T locked(String rideId, Supplier<T> action) {
        try {
            return rideLockService.withLock(rideId, action);
        } catch (BookingException e) {
            throw conflict(e.getMessage());
        }
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(CONFLICT, message);
    }

    /** Null-tolerant ordered metadata map (Map.of rejects nulls). */
    private static Map<String, Object> metadata(Object... keyValues) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < keyValues.length; i += 2) {
            m.put((String) keyValues[i], keyValues[i + 1]);
        }
        return m;
    }

    private static boolean hasText(String value) { return value != null && !value.isBlank(); }
}
