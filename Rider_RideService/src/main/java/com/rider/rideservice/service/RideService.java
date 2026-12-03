package com.rider.rideservice.service;

import com.rider.rideservice.security.TenantAccess;
import com.rider.rideservice.operator.SaleOperator;
import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.rideservice.client.DispatchServiceClient;
import com.rider.rideservice.client.LocationServiceClient;
import com.rider.rideservice.client.NmsServiceClient;
import com.rider.rideservice.client.PricingServiceClient;
import com.rider.rideservice.client.dto.DriverSummary;
import com.rider.rideservice.client.dto.NotificationRequest;
import com.rider.rideservice.client.dto.PricingQuoteVerifyRequest;
import com.rider.rideservice.client.dto.PricingQuoteVerifyResponse;
import com.rider.rideservice.config.RideServiceProperties;
import com.rider.rideservice.config.RideSettings;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.shared.Money;
import com.rider.rideservice.dto.ActiveRideResponse;
import com.rider.rideservice.dto.CancelRideRequest;
import com.rider.rideservice.dto.CreateRideRequest;
import com.rider.rideservice.dto.PaymentResultRequest;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.entity.TripHistoryEntity;
import com.rider.rideservice.events.EventBusPublisher;
import com.rider.rideservice.events.RideCompletedEvent;
import com.rider.rideservice.events.RideCreatedEvent;
import com.rider.rideservice.events.RideEventConstants;
import com.rider.rideservice.model.CashCollectionChannel;
import com.rider.rideservice.model.DirectCollection;
import com.rider.rideservice.model.DisputeStatus;
import com.rider.rideservice.model.PaymentStatus;
import com.rider.rideservice.model.RideConstants;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.model.VehicleTypeCodes;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.repository.TripHistoryRepository;
import com.rider.rideservice.shared.exception.BookingException;
import com.rider.rideservice.shared.exception.NotFoundException;
import com.rider.rideservice.shared.exception.RideConflictException;
import com.rider.rideservice.shared.exception.TooManyAttemptsException;
import com.rider.rideservice.statemachine.RideStateMachine;
import com.rider.rideservice.websocket.RideEventMessage;
import com.rider.rideservice.websocket.RideEventPublisher;
import com.rider.rideservice.model.PaymentMethods;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Owns the ride record and drives it through the RideStateMachine.
 * Ported (and re-scoped down to Ride-only concerns) from the monolith's
 * UserBookingService / RideRequestFactory / RideStatusTransitionValidator /
 * RideCancellationHelper. No fare formula, no driver profile, no GPS storage —
 * those are delegated to Pricing / Driver / Location services respectively.
 */
@Service
@Slf4j
public class RideService {

    private static final Set<RideStatus> FREELY_CANCELLABLE = Set.of(
            RideStatus.CREATED, RideStatus.SEARCHING, RideStatus.DRIVER_ASSIGNED, RideStatus.DRIVER_ACCEPTED);

    /**
     * Terminal/closed statuses per RideStatus's own javadoc ("Failure states" plus the
     * successful end-of-life state CLOSED) — anything NOT in this set counts as "active" for
     * {@link #findActiveRide}. Reused as-is rather than inventing a new active/inactive
     * grouping, per the authoritative list already documented on RideStatus.
     */
    // PAYMENT_COMPLETED is paid and closes right after; counting it as active made the apps reopen the last finished
    // ride's summary (and its rating sheet) on every start. Unpaid finished rides (RIDE_COMPLETED, PAYMENT_PENDING)
    // stay active: the customer still owes the fare, and account deletion must still wait for them.
    private static final List<RideStatus> TERMINAL_STATUSES = List.of(
            RideStatus.CLOSED, RideStatus.CANCELLED, RideStatus.EXPIRED,
            RideStatus.NO_DRIVER, RideStatus.PAYMENT_FAILED, RideStatus.PAYMENT_COMPLETED);

    private final RideRequestRepository rideRequestRepository;
    private final TripHistoryRepository tripHistoryRepository;
    private final RideStateMachine stateMachine;
    private final RideLifecycleLogger lifecycleLogger;
    private final RideLockService rideLockService;
    private final RideEventPublisher eventPublisher;
    private final PricingServiceClient pricingServiceClient;
    private final DispatchServiceClient dispatchServiceClient;
    private final LocationServiceClient locationServiceClient;
    private final NmsServiceClient nmsServiceClient;
    private final RideSettings properties;
    private final EventBusPublisher eventBusPublisher;
    private final Clock clock;

    /** As the full constructor, on the system UTC clock (kept for callers built before the waiting charge). */
    public RideService(RideRequestRepository rideRequestRepository, TripHistoryRepository tripHistoryRepository,
                       RideStateMachine stateMachine, RideLifecycleLogger lifecycleLogger, RideLockService rideLockService,
                       RideEventPublisher eventPublisher, PricingServiceClient pricingServiceClient,
                       DispatchServiceClient dispatchServiceClient, LocationServiceClient locationServiceClient,
                       NmsServiceClient nmsServiceClient, RideSettings properties, EventBusPublisher eventBusPublisher) {
        this(rideRequestRepository, tripHistoryRepository, stateMachine, lifecycleLogger, rideLockService, eventPublisher,
                pricingServiceClient, dispatchServiceClient, locationServiceClient, nmsServiceClient, properties,
                eventBusPublisher, Clock.systemUTC());
    }

    /** @param clock time of arrival at pickup and of the trip start (waiting charge), injected so tests are exact */
    @Autowired
    public RideService(RideRequestRepository rideRequestRepository, TripHistoryRepository tripHistoryRepository,
                       RideStateMachine stateMachine, RideLifecycleLogger lifecycleLogger, RideLockService rideLockService,
                       RideEventPublisher eventPublisher, PricingServiceClient pricingServiceClient,
                       DispatchServiceClient dispatchServiceClient, LocationServiceClient locationServiceClient,
                       NmsServiceClient nmsServiceClient, RideSettings properties, EventBusPublisher eventBusPublisher,
                       Clock clock) {
        this.rideRequestRepository = rideRequestRepository;
        this.tripHistoryRepository = tripHistoryRepository;
        this.stateMachine = stateMachine;
        this.lifecycleLogger = lifecycleLogger;
        this.rideLockService = rideLockService;
        this.eventPublisher = eventPublisher;
        this.pricingServiceClient = pricingServiceClient;
        this.dispatchServiceClient = dispatchServiceClient;
        this.locationServiceClient = locationServiceClient;
        this.nmsServiceClient = nmsServiceClient;
        this.properties = properties;
        this.eventBusPublisher = eventBusPublisher;
        this.clock = clock;
    }

    /** The clock this service stamps arrival and start with (shared with the services that build on it). */
    Clock clock() {
        return clock;
    }

    // ── Creation ──────────────────────────────────────────────────────────────

    /**
     * Persists a new ride in CREATED status and immediately kicks off driver search. Runs in one
     * transaction that does DB work only: the Location/Pricing HTTP calls are made beforehand by
     * {@code RideCreationService}, which passes the resolved fare in, so no database connection is
     * held while waiting on another service.
     *
     * @param estimatedFare the Pricing estimate, or null when Pricing was unavailable (degraded)
     * @throws RideConflictException if the customer already has a ride in dispatch or in trip
     *         (one active ride per customer; also enforced by a partial unique index).
     */
    @Transactional
    public RideRequestEntity createRideWithFare(CreateRideRequest req, BigDecimal estimatedFare) {
        return createRideWithFare(req, estimatedFare, null);
    }

    /**
     * As {@link #createRideWithFare(CreateRideRequest, BigDecimal)}, also recording the route distance so the driver is
     * shown how far the trip is.
     *
     * @param distanceKm route distance from pickup to drop, null when Location could not provide a route
     */
    @Transactional
    public RideRequestEntity createRideWithFare(CreateRideRequest req, BigDecimal estimatedFare, Double distanceKm) {
        return createRideWithFare(req, estimatedFare, distanceKm, null);
    }

    /**
     * As {@link #createRideWithFare(CreateRideRequest, BigDecimal, Double)}, also storing the pickup city resolved by
     * {@code RideCreationService} (sent on to Dispatch in the ride-created event).
     *
     * @param cityCode the operating city of the pickup point, null when it is in no city or could not be resolved
     */
    @Transactional
    public RideRequestEntity createRideWithFare(CreateRideRequest req, BigDecimal estimatedFare, Double distanceKm,
                                                String cityCode) {
        return createRideWithFare(req, estimatedFare, distanceKm, cityCode, null);
    }

    /**
     * As {@link #createRideWithFare(CreateRideRequest, BigDecimal, Double, String)}, also storing the ride's operator chosen at
     * booking (never changed afterwards).
     *
     * @param operator the organization or franchise operating the ride, null when not decided
     */
    @Transactional
    public RideRequestEntity createRideWithFare(CreateRideRequest req, BigDecimal estimatedFare, Double distanceKm,
                                                String cityCode, SaleOperator operator) {
        String vehicleType = VehicleTypeCodes.normalize(req.vehicleType());
        requireNoActiveRide(req.customerId());

        RideRequestEntity ride = RideRequestEntity.builder()
                .id(UUID.randomUUID().toString())
                .customerId(req.customerId())
                .pickupLat(req.pickupLat())
                .pickupLng(req.pickupLng())
                .pickupAddress(req.pickupAddress())
                .dropLat(req.dropLat())
                .dropLng(req.dropLng())
                .dropAddress(req.dropAddress())
                .vehicleType(vehicleType)
                .estimatedFare(Money.scale(estimatedFare))
                .distanceKm(distanceKm)
                .promoCode(req.promoCode())
                .paymentMethod(req.paymentMethod() != null ? req.paymentMethod() : "Cash")
                .notes(req.notes())
                .ridePreferences(req.ridePreferences() != null ? req.ridePreferences() : List.of())
                .status(RideStatus.CREATED)
                .tenantId(TenantAccess.stamp())
                .cityCode(cityCode)
                .operatorType(operator == null ? null : operator.type().name())
                .operatorId(operator == null ? null : operator.id())
                .createdAt(LocalDateTime.now())
                .build();

        RideRequestEntity saved = rideRequestRepository.save(ride);
        lifecycleLogger.log(saved.getId(), "ride_created", null, RideStatus.CREATED,
                req.customerId(), "USER", null);

        startSearch(saved);
        return saved;
    }

    /**
     * Kicks off driver search by publishing to Kafka rather than calling Dispatch service
     * synchronously — decouples ride creation from Dispatch's own availability/latency (see
     * {@link RideCreatedEvent}'s javadoc). If the event is never consumed (broker or Dispatch
     * down), the ride stays in SEARCHING and is auto-expired to NO_DRIVER by
     * {@link NoDriverTimeoutService}, same safety net an unmatched search already had.
     * <p>
     * Package-private so {@link ScheduledRideService} dispatches an activated scheduled ride
     * through exactly this code path (state change, lifecycle row and outbox event are written in
     * the caller's transaction, so a crash can never leave one without the other).
     */
    void startSearch(RideRequestEntity ride) {
        stateMachine.validate(ride.getStatus(), RideStatus.SEARCHING);
        RideStatus from = ride.getStatus();
        ride.setStatus(RideStatus.SEARCHING);
        // The no-driver timeout counts from here (a scheduled ride searches long after it was booked).
        ride.setSearchStartedAt(LocalDateTime.now(clock));
        rideRequestRepository.save(ride);
        lifecycleLogger.log(ride.getId(), "search_started", from, RideStatus.SEARCHING,
                "SYSTEM", "SYSTEM", null);

        eventBusPublisher.publish(RideEventConstants.TOPIC_RIDE_CREATED, new RideCreatedEvent(
                ride.getId(), ride.getPickupLat(), ride.getPickupLng(),
                ride.getVehicleType(),
                null, ride.getCustomerId(), ride.getTenantId(), ride.getCityCode()));
    }

    // ── Reads ─────────────────────────────────────────────────────────────────

    /** @throws NotFoundException if no ride exists with this id. */
    public RideRequestEntity getRide(String rideId) {
        return rideRequestRepository.findById(rideId)
                .orElseThrow(() -> new NotFoundException("Ride not found: " + rideId));
    }

    /**
     * Looks up driver display info for {@code RideResponse.driverSummary} — used by the
     * single-ride {@code GET /rides/{rideId}} read only (see RideResponse javadoc for why
     * {@code GET /rides/history} deliberately skips this: enriching every row of a page would
     * be an N+1 of blocking Dispatch calls).
     *
     * Non-fatal on failure, mirroring how {@code createRide} degrades when Pricing/Location are
     * unavailable: a Dispatch outage or an unknown driverId must not fail the ride fetch, it
     * just means the client falls back to showing only the bare {@code driverId}.
     */
    public DriverSummary lookupDriverSummary(String driverId) {
        if (driverId == null) {
            return null;
        }
        try {
            return dispatchServiceClient.getDriverSummary(driverId).orElse(null);
        } catch (DownstreamUnavailableException e) {
            log.warn("Driver summary unavailable for driverId {} ({}); returning ride without it", driverId, e.reason());
            return null;
        } catch (Exception e) {
            log.warn("Driver summary lookup failed for driverId {}: {}", driverId, e.getMessage());
            return null;
        }
    }

    /**
     * Backs {@code GET /rides/active?customerId=} — a minimal inter-service check used by
     * Rider_CustomerService's account-deletion safety guard to block a hard delete while the
     * customer has a ride still in flight. Uses a single focused repository query
     * (excluding {@link #TERMINAL_STATUSES}) rather than fetching the customer's whole ride
     * history and filtering in Java.
     */
    public ActiveRideResponse findActiveRide(String customerId) {
        return rideRequestRepository
                .findFirstByCustomerIdAndStatusNotInOrderByCreatedAtDesc(customerId, TERMINAL_STATUSES)
                .map(ride -> ActiveRideResponse.of(ride.getId()))
                .orElse(ActiveRideResponse.none());
    }

    /**
     * @throws BookingException if neither customerId nor driverId is supplied — at least one
     *         filter is required, this never returns the unfiltered full ride table.
     */
    public Page<RideRequestEntity> history(String customerId, String driverId, Pageable pageable) {
        if (customerId != null && driverId != null) {
            return rideRequestRepository.findByCustomerIdAndDriverId(customerId, driverId, pageable);
        } else if (customerId != null) {
            return rideRequestRepository.findByCustomerId(customerId, pageable);
        } else if (driverId != null) {
            return rideRequestRepository.findByDriverId(driverId, pageable);
        }
        throw new BookingException("customerId or driverId is required");
    }

    // ── Assignment (called by Dispatch service) ─────────────────────────────────

    /**
     * Called by Dispatch service once it has matched a driver (SEARCHING -> DRIVER_ASSIGNED).
     * @throws BookingException if the ride is not in a status from which SEARCHING can advance.
     * @throws RideConflictException if the driver is already on another active ride.
     */
    @Transactional
    public RideRequestEntity assignDriver(String rideId, String driverId) {
        return assignDriver(rideId, driverId, null);
    }

    /**
     * As {@link #assignDriver(String, String)}, also applying the new driver's long-pickup fee (computed beforehand by
     * {@code RideAssignmentService}, outside this transaction): it replaces any previous driver's fee in
     * {@code estimatedFare}. A repeat for the driver who already holds the ride changes nothing, so the fee is never
     * added twice.
     *
     * @param longPickupFee the fee for this driver, null or 0 when none applies
     */
    @Transactional
    public RideRequestEntity assignDriver(String rideId, String driverId, BigDecimal longPickupFee) {
        RideRequestEntity existing = getRide(rideId);
        if (java.util.Objects.equals(existing.getDriverId(), driverId)
                && (existing.getStatus() == RideStatus.DRIVER_ASSIGNED || existing.getStatus() == RideStatus.DRIVER_ACCEPTED)) return existing;
        if (driverId != null && rideRequestRepository.existsByDriverIdAndStatusInAndIdNot(
                driverId, RideConstants.DRIVER_ACTIVE_STATUSES, rideId)) {
            throw new RideConflictException("Driver is already assigned to another active ride.");
        }
        RideRequestEntity ride = rideLockService.withLock(rideId, () -> {
              RideRequestEntity r = getRide(rideId);
            RideStatus from = r.getStatus();
            RideStatus to = stateMachine.transition(from, "driver_assigned");

            r.setDriverId(driverId);
            r.setStatus(to);
            LongPickupFees.apply(r, longPickupFee);
            // (Re)generated on every assignment, not just once -- a ride reassigned after a
            // driver cancellation must not keep a pickup code the old driver already saw.
            // Generated here (not at ride-request time) since there's no point showing the
            // rider a pickup code before a driver even exists to hand it to. Verified by
            // startRide -- see that method's javadoc for why this field previously sat unused.
            r.setOtp(generateOtp());
            r.setOtpVerified(false);
            RideRequestEntity saved = rideRequestRepository.save(r);

            lifecycleLogger.log(rideId, "driver_assigned", from, to, driverId, "SYSTEM",
                    saved.getLongPickupFee() != null
                            ? Map.of("driverId", driverId, "longPickupFee", saved.getLongPickupFee())
                            : Map.of("driverId", driverId));
            eventPublisher.publish(rideId, "DRIVER_ASSIGNED", to.name());
            return saved;
        });
        notifyRide(ride, "DRIVER_ASSIGNED", Map.of("driverId", driverId));
        return ride;
    }

    /** DRIVER_ASSIGNED -> DRIVER_ACCEPTED. */
    @Transactional
    public RideRequestEntity driverAccept(String rideId) {
        RideRequestEntity existing = getRide(rideId);
        if (existing.getStatus() == RideStatus.DRIVER_ACCEPTED) return existing;
        return applyEvent(rideId, "driver_accepted", "DRIVER", "DRIVER_ACCEPTED", null);
    }

    /** DRIVER_ACCEPTED -> DRIVER_ARRIVING. */
    @Transactional
    public RideRequestEntity driverArriving(String rideId) {
        return driverArriving(rideId, null);
    }

    /**
     * As {@link #driverArriving(String)}, writing {@code metadata} (the driver's position check, see
     * {@code DriverTripService}) on the lifecycle row.
     */
    @Transactional
    public RideRequestEntity driverArriving(String rideId, Map<String, Object> metadata) {
        RideRequestEntity ride = applyEvent(rideId, "driver_arriving", "DRIVER", "DRIVER_ARRIVING", null, metadata, null);
        // NMS's NotificationEvent enum has no dedicated "driver arriving" entry yet (only
        // DRIVER_ASSIGNED/DRIVER_ARRIVED) -- sent as-is per the HLD's critical-event list; until
        // NMS gets a DRIVER_ARRIVING template configured this call safely no-ops (no active
        // template -> all channels fail -> non-fatal, same as any other NMS outage here).
        notifyRide(ride, "DRIVER_ARRIVING", Map.of());
        return ride;
    }

    /** DRIVER_ARRIVING -> DRIVER_AT_PICKUP. */
    @Transactional
    public RideRequestEntity driverArrivedAtPickup(String rideId) {
        return driverArrivedAtPickup(rideId, null, null);
    }

    /**
     * As {@link #driverArrivedAtPickup(String)}, writing {@code metadata} on the lifecycle row and applying
     * {@code update} (e.g. the arrival distance) to the ride inside the same lock and save.
     */
    @Transactional
    public RideRequestEntity driverArrivedAtPickup(String rideId, Map<String, Object> metadata,
                                                   Consumer<RideRequestEntity> update) {
        return driverArrivedAtPickup(rideId, metadata, update, null);
    }

    /**
     * As {@link #driverArrivedAtPickup(String, Map, Consumer)}, also starting the waiting timer: the arrival time (from
     * the injected clock), the city's free waiting minutes ({@code ride.waiting.freeMinutes}) and the per-minute rate
     * are stored on the ride. The DRIVER_ARRIVED frame (status DRIVER_AT_PICKUP) and notification carry
     * {@code arrivedAtPickupAt}, {@code freeWaitingMinutes} and {@code waitingChargePerMin}.
     *
     * @param waitingChargePerMin the rate resolved beforehand from Pricing ({@link WaitingRateResolver}, outside the
     *                            transaction); null means 0 (e.g. the arrival caught up by a verified start OTP)
     */
    @Transactional
    public RideRequestEntity driverArrivedAtPickup(String rideId, Map<String, Object> metadata,
                                                   Consumer<RideRequestEntity> update, BigDecimal waitingChargePerMin) {
        Instant arrivedAt = clock.instant();
        BigDecimal rate = WaitingCharges.rateSnapshot(waitingChargePerMin);
        RideRequestEntity ride = applyEvent(rideId, "driver_at_pickup", "DRIVER", metadata, r -> {
            if (update != null) {
                update.accept(r);
            }
            r.setArrivedAtPickupAt(arrivedAt);
            r.setFreeWaitingMinutes(properties.waitingFreeMinutes(r.getCityCode(), r.getTenantId()));
            r.setWaitingChargePerMin(rate);
        }, (r, to) -> RideEventMessage.builder().event(RideNotificationConstants.EVENT_DRIVER_ARRIVED)
                .rideId(rideId).status(to.name()).arrivedAtPickupAt(r.getArrivedAtPickupAt())
                .freeWaitingMinutes(r.getFreeWaitingMinutes()).waitingChargePerMin(r.getWaitingChargePerMin()).build());
        Map<String, String> variables = new java.util.LinkedHashMap<>();
        variables.put(RideNotificationConstants.VAR_ARRIVED_AT_PICKUP_AT, String.valueOf(ride.getArrivedAtPickupAt()));
        variables.put(RideNotificationConstants.VAR_FREE_WAITING_MINUTES, String.valueOf(ride.getFreeWaitingMinutes()));
        variables.put(RideNotificationConstants.VAR_WAITING_CHARGE_PER_MIN, plain(ride.getWaitingChargePerMin()));
        notifyRide(ride, RideNotificationConstants.EVENT_DRIVER_ARRIVED, variables);
        return ride;
    }

    /**
     * Verifies the rider-facing pickup OTP (generated in {@link #assignDriver}) and starts the
     * trip. The OTP is mandatory, is compared in constant time, and is never logged. After
     * {@code rider.start-otp.max-attempts} consecutive wrong values the ride's start is locked for
     * {@code rider.start-otp.lockout-minutes}. The attempt counter lives on the ride row.
     * <p>
     * {@code noRollbackFor} keeps the failed-attempt counter committed when this method rejects
     * the request; nothing else is written before the OTP check passes.
     *
     * @throws BookingException if the OTP is missing, wrong, or the ride is not at pickup (400).
     * @throws TooManyAttemptsException if start is locked after too many wrong OTPs (429).
     */
    @Transactional(noRollbackFor = {BookingException.class, TooManyAttemptsException.class})
    public RideRequestEntity startRide(String rideId, String otp) {
        return startRide(rideId, otp, null);
    }

    /** As {@link #startRide(String, String)}, writing {@code metadata} on the {@code ride_started} lifecycle row. */
    @Transactional(noRollbackFor = {BookingException.class, TooManyAttemptsException.class})
    public RideRequestEntity startRide(String rideId, String otp, Map<String, Object> metadata) {
        if (otp == null || otp.isBlank()) {
            throw new BookingException("The pickup OTP is required to start the ride.");
        }
        RideRequestEntity ride = getRide(rideId);
        verifyStartOtp(ride, otp.trim());
        ride.setOtpVerified(true);
        ride.setOtpFailedAttempts(0);
        ride.setOtpLockedUntil(null);
        rideRequestRepository.save(ride);
        // A correct pickup OTP proves the driver is with the customer. The driver app reports "arriving" and
        // "arrived" as fire-and-forget progress signals, so when one was missed the ride is still ACCEPTED or
        // ARRIVING here; catch it up through those steps instead of refusing to start a verified trip.
        if (ride.getStatus() == RideStatus.DRIVER_ACCEPTED) {
            driverArriving(rideId);
        }
        if (getRide(rideId).getStatus() == RideStatus.DRIVER_ARRIVING) {
            driverArrivedAtPickup(rideId);
        }
        // The waiting charge is fixed here, inside the same lock and save as the status change; WaitingCharges.apply is
        // idempotent and a second start is refused by the state machine, so the charge is never added twice.
        Instant startedAt = clock.instant();
        RideRequestEntity started = applyEvent(rideId, "ride_started", "DRIVER", metadata,
                r -> WaitingCharges.apply(r, startedAt),
                (r, to) -> RideEventMessage.builder().event(RideNotificationConstants.EVENT_RIDE_STARTED).rideId(rideId)
                        .status(to.name()).waitingMinutes(r.getWaitingMinutes()).waitingCharge(r.money(r.getWaitingCharge()))
                        .build());
        notifyRide(started, RideNotificationConstants.EVENT_RIDE_STARTED, Map.of(
                RideNotificationConstants.VAR_WAITING_MINUTES, String.valueOf(zeroIfNull(started.getWaitingMinutes())),
                RideNotificationConstants.VAR_WAITING_CHARGE, plain(started.getWaitingCharge())));
        return started;
    }

    private void verifyStartOtp(RideRequestEntity ride, String otp) {
        RideServiceProperties.StartOtp limits = properties.startOtp(ride.getCityCode(), ride.getTenantId());
        LocalDateTime now = LocalDateTime.now();

        LocalDateTime lockedUntil = ride.getOtpLockedUntil();
        if (lockedUntil != null) {
            if (lockedUntil.isAfter(now)) {
                long seconds = Math.max(1, Duration.between(now, lockedUntil).toSeconds());
                throw new TooManyAttemptsException(
                        "Too many incorrect OTP attempts. Please try again in " + ((seconds + 59) / 60) + " minute(s).",
                        seconds);
            }
            rideRequestRepository.resetOtpAttempts(ride.getId());
            ride.setOtpFailedAttempts(0);
            ride.setOtpLockedUntil(null);
        }

        boolean matches = ride.getOtp() != null && MessageDigest.isEqual(
                ride.getOtp().getBytes(StandardCharsets.UTF_8), otp.getBytes(StandardCharsets.UTF_8));
        if (matches) {
            return;
        }

        int attempts = (ride.getOtpFailedAttempts() == null ? 0 : ride.getOtpFailedAttempts()) + 1;
        long lockSeconds = Duration.ofMinutes(limits.lockoutMinutes()).toSeconds();
        rideRequestRepository.recordFailedOtpAttempt(
                ride.getId(), limits.maxAttempts(), now.plusSeconds(lockSeconds));
        log.warn("Incorrect start OTP for ride {} (attempt {}/{})", ride.getId(), attempts, limits.maxAttempts());
        if (attempts >= limits.maxAttempts()) {
            throw new TooManyAttemptsException(
                    "Too many incorrect OTP attempts. Starting this ride is locked for "
                            + limits.lockoutMinutes() + " minute(s).", lockSeconds);
        }
        throw new BookingException("Incorrect OTP. Please check with the rider and try again ("
                + (limits.maxAttempts() - attempts) + " attempt(s) left).");
    }

    /** Package-private so AdminRideService reuses the same pickup-code generation. */
    String generateOtp() {
        return String.format("%04d", new SecureRandom().nextInt(10_000));
    }

    /**
     * RIDE_STARTED -> RIDE_COMPLETED, then immediately advances to PAYMENT_PENDING and syncs
     * the ride into trip_history. {@code finalFare} overrides the estimated fare when supplied.
     */
    @Transactional
    public RideRequestEntity completeRide(String rideId, BigDecimal finalFare) {
        return completeRide(rideId, finalFare, null, null);
    }

    /**
     * As {@link #completeRide(String, BigDecimal)}, writing {@code metadata} (the drop-distance check) on the lifecycle
     * row and applying {@code update} (actual drop point, distance) in the same lock and save.
     */
    @Transactional
    public RideRequestEntity completeRide(String rideId, BigDecimal finalFare, Map<String, Object> metadata,
                                          Consumer<RideRequestEntity> update) {
        return finishTrip(rideId, new TripCompletion("ride_completed", null, "DRIVER", finalFare, metadata, update, null));
    }

    /**
     * Ends the trip: the ride moves to RIDE_COMPLETED by {@code completion.event()} (from RIDE_STARTED, or from
     * EARLY_DROP_REQUESTED for an accepted early drop), then exactly as every completion: RIDE_COMPLETED frame and
     * notification, trip history, PAYMENT_PENDING. Package-private for {@code EarlyDropService}. Refused with 409
     * {@code RIDE_FARE_UNAVAILABLE} when neither {@code completion.finalFare()} nor the ride has an amount.
     * <p>
     * Runs inside the caller's transaction: the frames are relayed after commit ({@code WebSocketRelayPublisher}) and
     * the NMS push is a row of the transactional outbox, so a completion that loses a race and rolls back publishes
     * nothing.
     */
    RideRequestEntity finishTrip(String rideId, TripCompletion completion) {
        BigDecimal finalFare = completion.finalFare();
        RideRequestEntity ride = rideLockService.withLock(rideId, () -> {
            RideRequestEntity r = getRide(rideId);
            RideStatus from = r.getStatus();
            RideStatus to = stateMachine.transition(from, completion.event());
            if (finalFare == null && r.getFinalFare() == null && r.getEstimatedFare() == null) {
                // A ride never reaches PAYMENT_PENDING without an amount (callers resolve it via TripFareResolver).
                throw TripFareResolver.fareUnavailable();
            }
            r.setStatus(to);
            if (finalFare != null) {
                r.setFinalFare(Money.scale(finalFare));
            }
            if (completion.update() != null) {
                completion.update().accept(r);
            }
            RideRequestEntity saved = rideRequestRepository.save(r);
            Map<String, Object> metadata = new java.util.LinkedHashMap<>();
            if (completion.metadata() != null) {
                metadata.putAll(completion.metadata());
            }
            if (finalFare != null) {
                metadata.put("finalFare", finalFare);
            }
            String actorId = completion.actorId() != null ? completion.actorId() : r.getDriverId();
            lifecycleLogger.log(rideId, completion.event(), from, to, actorId, completion.actorRole(),
                    metadata.isEmpty() ? null : metadata, r.getDriverId());
            if (completion.leadingFrame() != null) {
                eventPublisher.publish(completion.leadingFrame());
            }
            eventPublisher.publish(rideId, "RIDE_COMPLETED", to.name(), null, saved.money(finalFare));
            eventBusPublisher.publish(RideEventConstants.TOPIC_RIDE_COMPLETED, completedEvent(saved));
            return saved;
        });

        notifyRide(ride, "RIDE_COMPLETED", finalFare != null
                ? Map.of("finalFare", finalFare.toPlainString()) : Map.of());
        syncTripHistory(ride);
        return advanceToPaymentPending(ride.getId());
    }

    /** The completed sale as consumers (earnings) read it: its operator as fixed at booking, the fare it ended with. */
    private static RideCompletedEvent completedEvent(RideRequestEntity ride) {
        BigDecimal fare = ride.getFinalFare() != null ? ride.getFinalFare() : ride.getEstimatedFare();
        return new RideCompletedEvent(RideEventConstants.RIDE_COMPLETED_SALE_PREFIX + ride.getId(), ride.getId(), ride.getTenantId(),
                ride.getCityCode(), ride.getOperatorType(), ride.getOperatorId(), ride.getCustomerId(), ride.getDriverId(),
                ride.getVehicleType(), ride.money(fare), LocalDateTime.now());
    }

    /**
     * RIDE_COMPLETED -> PAYMENT_PENDING. The PAYMENT_PENDING frame and push carry what is now owed ({@code finalFare},
     * else the estimate), the upper-case {@code paymentMethod} and the {@code waitingCharge} included in it, so the
     * customer app moves to its payment screen even when it missed the socket (B4).
     */
    private RideRequestEntity advanceToPaymentPending(String rideId) {
        RideRequestEntity ride = applyEvent(rideId, "payment_pending", "SYSTEM", null, null,
                (r, to) -> RideEventMessage.builder().event(RideNotificationConstants.EVENT_PAYMENT_PENDING)
                        .rideId(rideId).status(to.name()).finalFare(r.money(amountDue(r)))
                        .paymentMethod(PaymentMethods.display(r.getPaymentMethod()))
                        .waitingCharge(r.money(r.getWaitingCharge())).build());
        notifyRide(ride, RideNotificationConstants.EVENT_PAYMENT_PENDING, Map.of(
                RideNotificationConstants.VAR_FINAL_FARE, plain(amountDue(ride)),
                RideNotificationConstants.VAR_PAYMENT_METHOD, PaymentMethods.display(ride.getPaymentMethod()),
                RideNotificationConstants.VAR_WAITING_CHARGE, plain(ride.getWaitingCharge())),
                RideNotificationConstants.CHANNELS_PUSH_IN_APP);
        return ride;
    }

    /** What the customer owes: the final fare when set, else the estimate (null when neither is known). */
    static BigDecimal amountDue(RideRequestEntity ride) {
        return ride.getFinalFare() != null ? ride.getFinalFare() : ride.getEstimatedFare();
    }

    /** Plain string of an amount for a template variable; "0.00" for null (variables are always strings). */
    static String plain(BigDecimal amount) {
        return amount == null ? BigDecimal.ZERO.setScale(Money.SCALE).toPlainString() : amount.toPlainString();
    }

    private static int zeroIfNull(Integer value) {
        return value == null ? 0 : value;
    }

    /** Called by the Payment service once it has processed (or failed to process) the fare. */
    @Transactional
    public RideRequestEntity applyPaymentResult(String rideId, PaymentResultRequest req) {
        return recordPaymentResult(rideId, req, null);
    }

    /**
     * {@link #applyPaymentResult} body; {@code collectedVia} (cash rides only, else null) is added to the lifecycle
     * metadata, the PAYMENT_COMPLETED frame and its notification variables.
     */
    private RideRequestEntity recordPaymentResult(String rideId, PaymentResultRequest req,
                                                  CashCollectionChannel collectedVia) {
        return rideLockService.withLock(rideId, () -> {
            RideRequestEntity ride = getRide(rideId);
            RideStatus from = ride.getStatus();

            boolean success = "COMPLETED".equalsIgnoreCase(req.status());
            if (!success && !"FAILED".equalsIgnoreCase(req.status())) {
                throw new BookingException("Unsupported payment result status");
            }
            if (ride.getPaymentStatus() == PaymentStatus.COMPLETED) {
                if (java.util.Objects.equals(ride.getPaymentId(), req.paymentId())) return ride;
                throw new BookingException("Ride already paid by another payment");
            }
            if (!success && from == RideStatus.PAYMENT_FAILED) return ride;
            String event = success
                    ? (from == RideStatus.PAYMENT_FAILED ? "payment_retry_completed" : "payment_completed")
                    : "payment_failed";
            RideStatus to = stateMachine.transition(from, event);

            ride.setPaymentId(req.paymentId());
            ride.setPaymentStatus(success ? PaymentStatus.COMPLETED : PaymentStatus.FAILED);
            if (success && collectedVia != null) {
                // a direct collection: the ledger posting and the Payment record read the channel from the ride
                ride.setCollectionChannel(collectedVia.name());
            }
            if (req.finalAmount() != null) {
                ride.setFinalFare(Money.scale(req.finalAmount().value()));
            }
            ride.setStatus(to);
            RideRequestEntity saved = rideRequestRepository.save(ride);

            Map<String, Object> metadata = collectedVia == null
                    ? Map.of(RideConstants.META_PAYMENT_STATUS, req.status())
                    : Map.of(RideConstants.META_PAYMENT_STATUS, req.status(),
                            RideConstants.META_COLLECTED_VIA, collectedVia.name());
            lifecycleLogger.log(rideId, event, from, to, req.paymentId(), "SYSTEM", metadata, ride.getDriverId());

            // The apps wait for the payment outcome: it is always published (with paymentStatus) before RIDE_CLOSED.
            // Frames and pushes are only sent on a real transition (the idempotent repeats above return earlier), and
            // both are bound to this transaction (frames relayed after commit, pushes in the outbox).
            String paymentStatus = saved.getPaymentStatus().name();
            if (success) {
                RideEventMessage completedFrame =
                        paymentFrame(saved, RideNotificationConstants.EVENT_PAYMENT_COMPLETED, to, paymentStatus);
                if (collectedVia != null) {
                    completedFrame.setCollectedVia(collectedVia.name());
                }
                eventPublisher.publish(completedFrame);
                RideStatus closedFrom = saved.getStatus();
                RideStatus closedTo = stateMachine.transition(closedFrom, "closed");
                saved.setStatus(closedTo);
                saved = rideRequestRepository.save(saved);
                lifecycleLogger.log(rideId, "closed", closedFrom, closedTo, "SYSTEM", "SYSTEM", null, saved.getDriverId());
                eventPublisher.publish(paymentFrame(saved, RideNotificationConstants.EVENT_RIDE_CLOSED, closedTo, paymentStatus));
                String fare = plain(amountDue(saved));
                String method = PaymentMethods.display(saved.getPaymentMethod());
                Map<String, String> completedVars = collectedVia == null
                        ? Map.of(RideNotificationConstants.VAR_FINAL_FARE, fare,
                                RideNotificationConstants.VAR_PAYMENT_METHOD, method)
                        : Map.of(RideNotificationConstants.VAR_FINAL_FARE, fare,
                                RideNotificationConstants.VAR_PAYMENT_METHOD, method,
                                RideNotificationConstants.VAR_COLLECTED_VIA, collectedVia.name());
                notifyRide(saved, RideNotificationConstants.EVENT_PAYMENT_COMPLETED, completedVars,
                        RideNotificationConstants.CHANNELS_PUSH_IN_APP);
                notifyRide(saved, RideNotificationConstants.EVENT_RIDE_CLOSED,
                        Map.of(RideNotificationConstants.VAR_FINAL_FARE, fare),
                        RideNotificationConstants.CHANNELS_PUSH_IN_APP);
            } else {
                eventPublisher.publish(paymentFrame(saved, "PAYMENT_FAILED", to, paymentStatus));
            }
            return saved;
        });
    }

    /** A payment-state frame: status, payment status, the fare charged and the upper-case payment method. */
    private static RideEventMessage paymentFrame(RideRequestEntity ride, String event, RideStatus status,
                                                 String paymentStatus) {
        return RideEventMessage.builder().event(event).rideId(ride.getId()).status(status.name())
                .paymentStatus(paymentStatus).finalFare(ride.money(amountDue(ride)))
                .paymentMethod(PaymentMethods.display(ride.getPaymentMethod())).build();
    }

    /**
     * Driver confirms they collected the fare directly. Only the ride's assigned driver may call it;
     * the ride must be a direct-collection ride ({@code Cash} or {@code UPI}, see {@link DirectCollection}) awaiting
     * payment (RIDE_COMPLETED is first advanced to PAYMENT_PENDING).
     * The payment is then recorded through {@link #applyPaymentResult} exactly like a successful online
     * payment, so status, events and WebSocket publications are identical, and the channel is stored on the ride
     * ({@code collectionChannel}). Repeating the call for an already-paid ride returns the current ride. The fare is
     * recorded as collected in cash; see
     * {@link #confirmCash(String, AuthPrincipal, CashCollectionChannel)} for a UPI collection.
     *
     * @throws org.springframework.security.access.AccessDeniedException caller is not the assigned driver (403)
     * @throws RideConflictException not a cash or UPI ride, or not in a payment-pending state (409)
     * @throws com.rider.rideservice.shared.exception.RideRuleException 409 {@code RIDE_FARE_UNAVAILABLE} when the ride
     *         has no fare at all
     */
    @Transactional
    public RideRequestEntity confirmCash(String rideId, AuthPrincipal principal) {
        return confirmCash(rideId, principal, CashCollectionChannel.CASH);
    }

    /**
     * As {@link #confirmCash(String, AuthPrincipal)}, recording how the driver collected the fare ({@code CASH}, or
     * {@code UPI} paid to the driver's own UPI id) in the lifecycle metadata, the PAYMENT_COMPLETED frame and push.
     * A null channel means CASH.
     */
    @Transactional
    public RideRequestEntity confirmCash(String rideId, AuthPrincipal principal, CashCollectionChannel collectedVia) {
        CashCollectionChannel channel = collectedVia == null ? CashCollectionChannel.CASH : collectedVia;
        // No outer lock: advanceToPaymentPending and applyPaymentResult each take the (non-reentrant)
        // per-ride lock themselves, and applyPaymentResult re-validates state and is idempotent per paymentId.
        RideRequestEntity ride = getRide(rideId);
        if (principal == null || !principal.isDriver() || principal.userId() == null
                || !principal.userId().equals(ride.getDriverId())) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "Only the assigned driver can confirm cash for this ride.");
        }
        if (!DirectCollection.isDirect(ride.getPaymentMethod())) {
            // Card and wallet rides are paid through the gateway or the wallet, never confirmed by the driver.
            throw new RideConflictException(RideConstants.MSG_NOT_DIRECT_COLLECTION);
        }
        if (ride.getPaymentStatus() == PaymentStatus.COMPLETED) {
            return ride;
        }
        if (ride.getDisputeStatus() == DisputeStatus.OPEN) {
            // The fare is under review: collecting it now would make an ops refund or fare change impossible to apply.
            throw new RideConflictException(RideDisputeConstants.MSG_CASH_BLOCKED_WHILE_DISPUTED);
        }
        BigDecimal amount = ride.getFinalFare() != null ? ride.getFinalFare() : ride.getEstimatedFare();
        if (amount == null) {
            // Never record a cash payment of no amount: an administrator sets the fare first (admin completion path).
            throw TripFareResolver.noFareToCollect();
        }
        if (ride.getStatus() == RideStatus.RIDE_COMPLETED) {
            advanceToPaymentPending(rideId);
        } else if (ride.getStatus() != RideStatus.PAYMENT_PENDING) {
            throw new RideConflictException("Cash cannot be confirmed while the ride is " + ride.getStatus() + ".");
        }
        return recordPaymentResult(rideId, new PaymentResultRequest(
                RideConstants.PAYMENT_RESULT_COMPLETED, RideConstants.CASH_PAYMENT_ID_PREFIX + rideId, ride.money(amount)),
                channel);
    }

    // ── Cancellation (HLD §3.2) ──────────────────────────────────────────────

    /**
     * Cancels a ride. The cancelling actor ({@code req.cancelledBy()}: CUSTOMER, DRIVER or SYSTEM;
     * absent means CUSTOMER) is recorded on the ride and selects the lifecycle event
     * ({@code cancelled_by_rider} / {@code cancelled_by_driver} / {@code cancelled_by_system}) and
     * the actor id/role in the audit row. The existing fee rule (flat fee from DRIVER_ARRIVING) is
     * unchanged but is charged only when the rider is the one cancelling.
     * @throws BookingException if the ride's current status is not in {@link #FREELY_CANCELLABLE}
     *         and is not DRIVER_ARRIVING (i.e. the trip has already started), or cancelledBy is not recognised.
     */
    @Transactional
    public RideRequestEntity cancel(String rideId, CancelRideRequest req) {
        String cancelledBy = normalizeCancelledBy(req.cancelledBy());
        RideRequestEntity ride = rideLockService.withLock(rideId, () -> {
            RideRequestEntity r = getRide(rideId);
            RideStatus from = r.getStatus();

            BigDecimal fee = BigDecimal.ZERO;
            if (FREELY_CANCELLABLE.contains(from)) {
                // REQUESTED/SEARCHING/DRIVER_ASSIGNED/DRIVER_ACCEPTED — cancellable freely.
            } else if (from == RideStatus.DRIVER_ARRIVING) {
                // Subject to configurable cancellation-fee policy -- rider-initiated cancels only.
                if (RideConstants.CANCELLED_BY_CUSTOMER.equals(cancelledBy)) {
                    fee = properties.cancellation(r.getCityCode(), r.getTenantId()).driverArrivingFee();
                }
            } else {
                throw new BookingException(
                        "Ride cannot be cancelled from status " + from + " (not normally cancellable once the trip has started)");
            }

            String event = cancelEventFor(cancelledBy);
            RideStatus to = stateMachine.transition(from, event);
            r.setStatus(to);
            r.setCancellationReason(req.reason());
            r.setCancelledBy(cancelledBy);
            r.setCancellationFee(fee);
            RideRequestEntity saved = rideRequestRepository.save(r);

            boolean byDriver = RideConstants.CANCELLED_BY_DRIVER.equals(cancelledBy);
            boolean bySystem = RideConstants.CANCELLED_BY_SYSTEM.equals(cancelledBy);
            String actorId = byDriver ? r.getDriverId() : bySystem ? "SYSTEM" : r.getCustomerId();
            String actorRole = byDriver ? "DRIVER" : bySystem ? "SYSTEM" : "USER";
            lifecycleLogger.log(rideId, event, from, to, actorId, actorRole,
                    Map.of("reason", String.valueOf(req.reason()), "fee", fee, "cancelledBy", cancelledBy), r.getDriverId());
            eventPublisher.publish(rideId, "RIDE_CANCELLED", to.name(),
                    req.reason(), null);
            return saved;
        });
        notifyRide(ride, "BOOKING_CANCELLED", req.reason() != null
                ? Map.of("reason", req.reason()) : Map.of());
        return ride;
    }

    /** Maps the request's free-text actor to a persisted value; blank means CUSTOMER (the historic default). */
    static String normalizeCancelledBy(String raw) {
        if (raw == null || raw.isBlank()) {
            return RideConstants.CANCELLED_BY_CUSTOMER;
        }
        return switch (raw.trim().toUpperCase(java.util.Locale.ROOT)) {
            case "CUSTOMER", "RIDER", "USER" -> RideConstants.CANCELLED_BY_CUSTOMER;
            case "DRIVER" -> RideConstants.CANCELLED_BY_DRIVER;
            case "SYSTEM" -> RideConstants.CANCELLED_BY_SYSTEM;
            default -> throw new BookingException("cancelledBy must be one of CUSTOMER, DRIVER or SYSTEM");
        };
    }

    private static String cancelEventFor(String cancelledBy) {
        return switch (cancelledBy) {
            case RideConstants.CANCELLED_BY_DRIVER -> RideConstants.EVENT_CANCELLED_BY_DRIVER;
            case RideConstants.CANCELLED_BY_SYSTEM -> RideConstants.EVENT_CANCELLED_BY_SYSTEM;
            default -> RideConstants.EVENT_CANCELLED_BY_RIDER;
        };
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    /**
     * One active ride per customer. Atomic with respect to races only together with the partial
     * unique index {@code uq_ride_requests_active_customer}; this check gives the friendly error
     * in the common (non-racing) case.
     */
    public void requireNoActiveRide(String customerId) {
        if (customerId != null && rideRequestRepository.existsByCustomerIdAndStatusIn(
                customerId, RideConstants.CUSTOMER_ACTIVE_STATUSES)) {
            throw new RideConflictException("You already have a ride in progress.");
        }
    }

    private RideRequestEntity applyEvent(String rideId, String event, String actorRole,
                                          String wsEvent, BigDecimal finalFare) {
        return applyEvent(rideId, event, actorRole, wsEvent, finalFare, null, null);
    }

    private RideRequestEntity applyEvent(String rideId, String event, String actorRole, String wsEvent,
                                          BigDecimal finalFare, Map<String, Object> metadata,
                                          Consumer<RideRequestEntity> update) {
        return applyEvent(rideId, event, actorRole, metadata, update, null, wsEvent, finalFare);
    }

    /**
     * Moves the ride by {@code event} under its lock, applies {@code update}, saves, writes the lifecycle row and
     * publishes the frame {@code frame} builds from the saved ride and its new status.
     */
    private RideRequestEntity applyEvent(String rideId, String event, String actorRole, Map<String, Object> metadata,
                                          Consumer<RideRequestEntity> update,
                                          java.util.function.BiFunction<RideRequestEntity, RideStatus, RideEventMessage> frame) {
        return applyEvent(rideId, event, actorRole, metadata, update, frame, null, null);
    }

    /** The shared body: {@code frame} when given, else the plain {@code wsEvent} frame with {@code finalFare}. */
    private RideRequestEntity applyEvent(String rideId, String event, String actorRole, Map<String, Object> metadata,
                                          Consumer<RideRequestEntity> update,
                                          java.util.function.BiFunction<RideRequestEntity, RideStatus, RideEventMessage> frame,
                                          String wsEvent, BigDecimal finalFare) {
        return rideLockService.withLock(rideId, () -> {
            RideRequestEntity ride = getRide(rideId);
            RideStatus from = ride.getStatus();
            RideStatus to = stateMachine.transition(from, event);
            ride.setStatus(to);
            if (update != null) {
                update.accept(ride);
            }
            RideRequestEntity saved = rideRequestRepository.save(ride);
            lifecycleLogger.log(rideId, event, from, to, ride.getDriverId(), actorRole,
                    metadata == null || metadata.isEmpty() ? null : metadata, ride.getDriverId());
            if (frame != null) {
                eventPublisher.publish(frame.apply(saved, to));
            } else {
                eventPublisher.publish(rideId, wsEvent, to.name(), null, saved.money(finalFare));
            }
            return saved;
        });
    }

    /**
     * Fires a rider-facing NMS notification for a critical ride-lifecycle event (HLD: driver
     * assigned/arriving/arrived, ride started/completed, cancellation). Recipient is always
     * the customer, addressed by {@code userIds} — this service only has {@code customerId} on
     * hand, not a phone number or email address, so SMS/EMAIL channels are a known gap (NMS
     * would need a customerId -> phone/email lookup this service doesn't perform).
     *
     * Non-fatal by design: NmsServiceClient.notify() already swallows its own failures, and this
     * wrapper additionally guards against a null ride/customerId so a notification never risks
     * the ride-state transition that just committed.
     */
    private Map<String, String> notificationVariables(String rideId, Map<String, String> variables) {
        var result = new java.util.HashMap<>(variables);
        result.put("rideId", rideId);
        return result;
    }

    /** Package-private so AdminRideService fires the same rider notifications. */
    void notifyRide(RideRequestEntity ride, String event, Map<String, String> variables) {
        notifyRide(ride, event, variables, null);
    }

    /**
     * As {@link #notifyRide(RideRequestEntity, String, Map)}, limited to {@code channels} (NMS channel names; null lets
     * NMS try every channel with an active template). Package-private for the services that send the new ride events.
     */
    void notifyRide(RideRequestEntity ride, String event, Map<String, String> variables, List<String> channels) {
        if (ride == null || ride.getCustomerId() == null) {
            return;
        }
        try {
            nmsServiceClient.notify(NotificationRequest.builder()
                    .event(event)
                    .variables(notificationVariables(ride.getId(), variables))
                    .userIds(List.of(ride.getCustomerId()))
                    .sourceService(RideNotificationConstants.NMS_SOURCE_SERVICE)
                    .eventCode(event)
                    .triggeringUserId(ride.getCustomerId())
                    .entityType(RideNotificationConstants.NMS_ENTITY_TYPE_RIDE)
                    .entityId(ride.getId())
                    .channels(channels)
                    .build());
        } catch (Exception e) {
            log.warn("Unexpected failure preparing NMS notification for ride {} event {}: {}",
                    ride.getId(), event, e.getMessage());
        }
    }

    /** Package-private so AdminRideService keeps trip_history in sync on admin completion. */
    void syncTripHistory(RideRequestEntity ride) {
        TripHistoryEntity history = tripHistoryRepository.findByRideId(ride.getId())
                .orElseGet(() -> TripHistoryEntity.builder()
                        .id(UUID.randomUUID().toString())
                        .rideId(ride.getId())
                        .build());
        history.setDriverId(ride.getDriverId());
        history.setCustomerId(ride.getCustomerId());
        history.setTenantId(ride.getTenantId());
        history.setPickupAddress(ride.getPickupAddress());
        history.setDropAddress(ride.getDropAddress());
        history.setPickupLat(ride.getPickupLat());
        history.setPickupLng(ride.getPickupLng());
        history.setDropLat(ride.getDropLat());
        history.setDropLng(ride.getDropLng());
        history.setDistanceKm(ride.getDistanceKm());
        history.setVehicleType(ride.getVehicleType());
        history.setFinalFare(ride.getFinalFare());
        history.setStatus(ride.getStatus());
        history.setTimestamp(ride.getCreatedAt());
        history.setCompletedAt(LocalDateTime.now());
        tripHistoryRepository.save(history);
    }

    /** Exposed for the /pricing/quote/verify integration when confirming a ride. */
    public PricingQuoteVerifyResponse verifyQuote(String rideId, String quoteToken) {
        RideRequestEntity ride = getRide(rideId);
        String vehicleType = ride.getVehicleType();
        return pricingServiceClient.verifyQuote(new PricingQuoteVerifyRequest(
                quoteToken, vehicleType, ride.getPickupLat(), ride.getPickupLng()));
    }
}
