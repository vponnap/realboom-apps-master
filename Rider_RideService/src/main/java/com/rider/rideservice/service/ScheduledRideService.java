package com.rider.rideservice.service;

import com.railcab.resilient.TenantIdPropagation;
import com.rider.rideservice.security.TenantAccess;
import com.rider.rideservice.shared.Money;
import com.rider.rideservice.operator.SaleOperator;
import com.rider.rideservice.config.RideSettings;
import com.rider.rideservice.dto.ScheduleRideRequest;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.model.VehicleTypeCodes;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.serviceability.PickupCity;
import com.rider.rideservice.serviceability.RideServiceabilityService;
import com.rider.rideservice.shared.exception.BookingException;
import com.rider.rideservice.shared.exception.NotFoundException;
import com.rider.rideservice.shared.exception.RideConflictException;
import com.rider.rideservice.statemachine.RideStateMachine;
import com.rider.rideservice.time.LegacyZoneTime;
import com.rider.rideservice.time.RideTimeProperties;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Advance-scheduled rides: booking, cancelling, rescheduling, reminding and activation.
 * <p>
 * <b>Time zone:</b> {@code scheduledAt} and {@code createdAt} are stored in zone-less TIMESTAMP columns
 * as wall-clock time in the legacy business zone ({@code railcab.time.legacy-zone}, default
 * Asia/Kolkata). Every comparison is made against the injected {@link Clock}'s instant expressed in
 * that zone. Inbound {@code scheduledAt} text without an offset is read in the same zone; text with
 * {@code Z} or an offset is converted to it before it reaches this class.
 */
@Service
@Slf4j
public class ScheduledRideService {

    /** NMS event key for the pre-pickup reminder (needs an active template in NMS). */

    private final RideRequestRepository rideRequestRepository;
    private final RideStateMachine stateMachine;
    private final RideLifecycleLogger lifecycleLogger;
    private final RideService rideService;
    private final RideSettings properties;
    private final Clock clock;
    private final ZoneId legacyZone;
    private final TransactionTemplate transaction;
    private final RideServiceabilityService serviceability;
    private final RideFareQuoter fareQuoter;

    public ScheduledRideService(RideRequestRepository rideRequestRepository, RideStateMachine stateMachine,
                                RideLifecycleLogger lifecycleLogger, RideService rideService,
                                RideSettings properties, Clock clock, RideTimeProperties timeProperties,
                                PlatformTransactionManager transactionManager,
                                RideServiceabilityService serviceability, RideFareQuoter fareQuoter) {
        this.rideRequestRepository = rideRequestRepository;
        this.stateMachine = stateMachine;
        this.lifecycleLogger = lifecycleLogger;
        this.rideService = rideService;
        this.properties = properties;
        this.clock = clock;
        this.legacyZone = timeProperties.zone();
        this.transaction = new TransactionTemplate(transactionManager);
        this.serviceability = serviceability;
        this.fareQuoter = fareQuoter;
    }

    /**
     * Creates a ride in SCHEDULED status for a future pickup — it does not enter the normal
     * RideStateMachine flow until {@link #activateDueScheduledRides()} moves it to CREATED.
     * <p>
     * The pickup city is resolved and the location refusals applied first, as for an instant booking (the city lookup
     * may call Config, so it runs before the short transaction that saves the ride). The trip is then quoted
     * ({@link RideFareQuoter}: route + Pricing estimate, also before the transaction) so the driver sees the fare;
     * when Pricing is down the ride is scheduled without a fare and quoted again at activation. Pricing's pickup
     * restriction is not checked here (scheduling never refused on it).
     *
     * @throws BookingException if scheduledAt is not strictly in the future (legacy zone).
     * @throws com.rider.rideservice.serviceability.RideNotServiceableException if the booking is refused for its
     *         location (only when {@code ride.serviceability.enforce} is on)
     */
    public RideRequestEntity scheduleRide(ScheduleRideRequest req) {
        LocalDateTime now = legacyNow();
        if (!req.scheduledAt().isAfter(now)) {
            throw new BookingException("scheduledAt must be in the future");
        }
        String tenantId = TenantAccess.stamp();
        PickupCity pickupCity = serviceability.checkBooking(req.pickupLat(), req.pickupLng(),
                req.dropLat(), req.dropLng(), tenantId);
        RideFareQuote quote = fareQuoter.quote(new RideFareQuery(req.pickupLat(), req.pickupLng(),
                req.dropLat(), req.dropLng(), VehicleTypeCodes.normalize(req.vehicleType()), null, req.customerId(),
                pickupCity.cityCode()));
        if (!quote.hasFare()) {
            log.warn("Scheduling a ride for customer {} without an estimated fare; it is quoted again at activation",
                    req.customerId());
        }
        return transaction.execute(status -> saveScheduled(req, now, tenantId, pickupCity.cityCode(),
                pickupCity.operator(), quote));
    }

    private RideRequestEntity saveScheduled(ScheduleRideRequest req, LocalDateTime now, String tenantId,
                                            String cityCode, SaleOperator operator, RideFareQuote quote) {
        RideRequestEntity ride = RideRequestEntity.builder()
                .id(UUID.randomUUID().toString())
                .customerId(req.customerId())
                .pickupLat(req.pickupLat())
                .pickupLng(req.pickupLng())
                .pickupAddress(req.pickupAddress())
                .dropLat(req.dropLat())
                .dropLng(req.dropLng())
                .dropAddress(req.dropAddress())
                .vehicleType(VehicleTypeCodes.normalize(req.vehicleType()))
                .paymentMethod(req.paymentMethod() != null ? req.paymentMethod() : "Cash")
                .scheduledAt(req.scheduledAt())
                .notes(req.notes())
                .estimatedFare(Money.scale(quote.estimatedFare()))
                .distanceKm(quote.distanceKm())
                .status(RideStatus.SCHEDULED)
                .tenantId(tenantId)
                .cityCode(cityCode)
                .operatorType(operator == null ? null : operator.type().name())
                .operatorId(operator == null ? null : operator.id())
                .createdAt(now)
                .build();

        RideRequestEntity saved = rideRequestRepository.save(ride);
        lifecycleLogger.log(saved.getId(), "ride_scheduled", null, RideStatus.SCHEDULED,
                req.customerId(), "USER", null);
        return saved;
    }

    /** Every ride (any status) ever scheduled by this customer, paginated. */
    public Page<RideRequestEntity> listScheduled(String customerId, Pageable pageable) {
        return rideRequestRepository.findByCustomerId(customerId, pageable);
    }

    /**
     * @throws BookingException if the ride does not exist, customerId is supplied and does not
     *         own the ride, or the ride has already left SCHEDULED status (been activated).
     */
    @Transactional
    public RideRequestEntity cancelScheduled(String rideId, String customerId) {
        RideRequestEntity ride = rideRequestRepository.findById(rideId)
                .orElseThrow(() -> new BookingException("Scheduled ride not found"));

        if (customerId != null && !customerId.equals(ride.getCustomerId())) {
            throw new BookingException("You can only cancel your own scheduled rides");
        }
        if (ride.getStatus() != RideStatus.SCHEDULED) {
            throw new BookingException("Only rides with SCHEDULED status can be cancelled");
        }

        RideStatus from = ride.getStatus();
        RideStatus to = stateMachine.transition(from, "cancelled_scheduled_by_rider");
        ride.setStatus(to);
        RideRequestEntity saved = rideRequestRepository.save(ride);
        lifecycleLogger.log(rideId, "cancelled_scheduled_by_rider", from, to, customerId, "USER", null);
        return saved;
    }

    /**
     * Moves a still-SCHEDULED ride to a new pickup time and re-arms its reminder. The new time
     * must be in the future and no further ahead than {@code rider.scheduled-ride.max-advance-days}.
     * A concurrent activation wins via the entity version and this call fails with HTTP 409.
     *
     * @throws NotFoundException if the ride does not exist.
     * @throws AccessDeniedException if {@code customerId} does not own the ride (403).
     * @throws BookingException if the ride is no longer SCHEDULED or the new time is outside the window.
     */
    @Transactional
    public RideRequestEntity reschedule(String rideId, String customerId, LocalDateTime newScheduledAt) {
        RideRequestEntity ride = rideRequestRepository.findById(rideId)
                .orElseThrow(() -> new NotFoundException("Scheduled ride not found: " + rideId));
        if (customerId == null || !customerId.equals(ride.getCustomerId())) {
            throw new AccessDeniedException("You can only reschedule your own scheduled rides");
        }
        if (ride.getStatus() != RideStatus.SCHEDULED) {
            throw new BookingException("Only rides with SCHEDULED status can be rescheduled");
        }
        LocalDateTime now = legacyNow();
        if (newScheduledAt == null || !newScheduledAt.isAfter(now)) {
            throw new BookingException("scheduledAt must be in the future");
        }
        int maxDays = properties.scheduledRide(ride.getCityCode(), ride.getTenantId()).maxAdvanceDays();
        if (newScheduledAt.isAfter(now.plusDays(maxDays))) {
            throw new BookingException("scheduledAt must be within " + maxDays + " days from now");
        }

        LocalDateTime previous = ride.getScheduledAt();
        ride.setScheduledAt(newScheduledAt);
        ride.setScheduledReminderSentAt(null);
        RideRequestEntity saved = rideRequestRepository.save(ride);
        lifecycleLogger.log(rideId, "scheduled_rescheduled", RideStatus.SCHEDULED, RideStatus.SCHEDULED,
                customerId, "USER", Map.of("from", String.valueOf(previous), "to", newScheduledAt.toString()));
        return saved;
    }

    /**
     * Activates SCHEDULED rides whose scheduledAt has arrived: each one is claimed with a
     * conditional update (SCHEDULED -> CREATED, so a second runner or a concurrent cancel/reschedule
     * cannot activate it twice) and then dispatched through {@link RideService#startSearch}, the same
     * path an immediate booking uses. The status change, lifecycle rows and the ride-created outbox
     * event commit in one transaction per ride, so a crash can neither strand a CREATED ride nor
     * lose the dispatch event. Runs under a lease lock so only one instance activates at a time.
     */
    @Scheduled(fixedRateString = "${rider.scheduled-ride.activation-check-interval-ms:60000}")
    @SchedulerLock(name = "scheduled-ride-activation", lockAtMostFor = "PT2M", lockAtLeastFor = "PT5S")
    public void activateDueScheduledRides() {
        List<RideRequestEntity> due = rideRequestRepository
                .findByStatusAndScheduledAtBefore(RideStatus.SCHEDULED, legacyNow());
        for (RideRequestEntity ride : due) {
            String rideId = ride.getId();
            try {
                RideFareQuote quote = quoteIfMissing(ride);
                transaction.executeWithoutResult(status -> activate(rideId, quote));
            } catch (RideConflictException e) {
                log.info("Scheduled ride {} not activated yet: {}", rideId, e.getMessage());
            } catch (Exception e) {
                log.error("Failed to activate scheduled ride {}: {}", rideId, e.getMessage());
            }
        }
    }

    /**
     * Quotes a due ride that was scheduled without a fare (Pricing was down then), outside any transaction and as the
     * ride's organization (the sweep has no caller). A ride that already has a fare is never re-quoted.
     */
    private RideFareQuote quoteIfMissing(RideRequestEntity ride) {
        if (ride.getEstimatedFare() != null) {
            return RideFareQuote.none();
        }
        if (ride.getTenantId() != null) {
            MDC.put(TenantIdPropagation.MDC_KEY, ride.getTenantId());
        }
        try {
            return fareQuoter.quote(new RideFareQuery(ride.getPickupLat(), ride.getPickupLng(), ride.getDropLat(),
                    ride.getDropLng(), ride.getVehicleType(), null, ride.getCustomerId(), ride.getCityCode()));
        } finally {
            MDC.remove(TenantIdPropagation.MDC_KEY);
        }
    }

    private void activate(String rideId, RideFareQuote quote) {
        RideRequestEntity current = rideRequestRepository.findById(rideId).orElse(null);
        if (current == null || current.getStatus() != RideStatus.SCHEDULED) {
            return;
        }
        rideService.requireNoActiveRide(current.getCustomerId());
        if (rideRequestRepository.transitionStatusIfCurrent(rideId, RideStatus.SCHEDULED,
                stateMachine.transition(RideStatus.SCHEDULED, "scheduled_activated")) == 0) {
            return;
        }
        RideRequestEntity ride = rideRequestRepository.findById(rideId).orElseThrow();
        lifecycleLogger.log(rideId, "scheduled_activated", RideStatus.SCHEDULED, ride.getStatus(),
                "SYSTEM", "SYSTEM", null);
        if (ride.getEstimatedFare() == null && quote.hasFare()) {
            ride.setEstimatedFare(Money.scale(quote.estimatedFare()));
            if (ride.getDistanceKm() == null) {
                ride.setDistanceKm(quote.distanceKm());
            }
        }
        rideService.startSearch(ride);
        log.info("Scheduled ride {} activated and sent to dispatch", rideId);
    }

    /**
     * Sends each still-SCHEDULED ride's customer a reminder {@code rider.scheduled-ride.reminder-lead-minutes}
     * before pickup, once per scheduled time (a reschedule re-arms it). The claim and the
     * notification enqueue share one transaction, so a failed enqueue is retried on the next run.
     */
    @Scheduled(fixedRateString = "${rider.scheduled-ride.reminder-check-interval-ms:60000}")
    @SchedulerLock(name = "scheduled-ride-reminder", lockAtMostFor = "PT2M", lockAtLeastFor = "PT5S")
    public void sendDueReminders() {
        LocalDateTime now = legacyNow();
        LocalDateTime cutoff = now.plusMinutes(properties.scheduledRide().reminderLeadMinutes());
        for (RideRequestEntity ride : rideRequestRepository.findScheduledDueForReminder(cutoff)) {
            if (ride.getScheduledAt() == null || !ride.getScheduledAt().isAfter(now)) {
                continue;
            }
            try {
                transaction.executeWithoutResult(status -> {
                    if (rideRequestRepository.claimScheduledReminder(ride.getId(), now) == 1) {
                        rideService.notifyRide(ride, RideNotificationConstants.SCHEDULED_RIDE_REMINDER_EVENT, Map.of(
                                "scheduledAt", String.valueOf(ride.getScheduledAt()),
                                "pickupAddress", String.valueOf(ride.getPickupAddress())));
                    }
                });
            } catch (Exception e) {
                log.warn("Failed to queue reminder for scheduled ride {}: {}", ride.getId(), e.getMessage());
            }
        }
    }

    private LocalDateTime legacyNow() {
        return LegacyZoneTime.now(clock.instant(), legacyZone);
    }
}
