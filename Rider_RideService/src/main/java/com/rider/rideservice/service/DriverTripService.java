package com.rider.rideservice.service;

import com.rider.rideservice.config.RideSettings;
import com.rider.rideservice.config.TripLocationSettings;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.DisputeReason;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.shared.exception.RideRuleException;
import com.rider.rideservice.statemachine.RideStateMachine;
import com.rider.rideservice.trip.DriverPositionResolver;
import com.rider.rideservice.trip.LocationOverrideReason;
import com.rider.rideservice.trip.ResolvedPosition;
import com.rider.rideservice.trip.RideParticipants;
import com.rider.rideservice.trip.TripConstants;
import com.rider.rideservice.trip.TripLocationMetadata;
import com.rider.rideservice.trip.TripLocationRules;
import com.rider.rideservice.trip.dto.LocationFixRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * The driver's trip steps as called from the app (driver-arriving, driver-arrived, start, complete; contract section 7.2):
 * only the ride's assigned driver may call them, the driver's position is resolved (Location ping, else the app's fix)
 * <b>before</b> any lock or transaction is taken, the arrival/completion distance rules of the ride's city are applied,
 * and every outcome, refusals included, is written to the lifecycle log. The state change itself is
 * {@link RideService}'s.
 * <p>
 * The driver app's {@code finalFare} is never trusted: completion always charges the ride's {@code estimatedFare}
 * (which already includes any long-pickup fee); a ride booked without an estimate (Pricing down) is re-quoted first
 * ({@link TripFareResolver}), and refused with 409 {@code RIDE_FARE_UNAVAILABLE} when no fare can be found.
 * Administrators correct fares through the internal admin API ({@code AdminRideService.overrideFare/forceComplete}),
 * which this class does not touch.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DriverTripService {

    /** Statuses start accepts: a verified pickup OTP catches up a missed "arriving"/"arrived" (see RideService.startRide). */
    private static final Set<RideStatus> STARTABLE = EnumSet.of(
            RideStatus.DRIVER_ACCEPTED, RideStatus.DRIVER_ARRIVING, RideStatus.DRIVER_AT_PICKUP);

    private final RideService rideService;
    private final RideStateMachine stateMachine;
    private final DriverPositionResolver positionResolver;
    private final RideSettings settings;
    private final RideLifecycleLogger lifecycleLogger;
    private final TripFareResolver fareResolver;
    private final WaitingRateResolver waitingRateResolver;
    private final RideDisputes rideDisputes;

    /** DRIVER_ACCEPTED -> DRIVER_ARRIVING; no distance rule, the position is only logged. */
    public RideRequestEntity driverArriving(String rideId, AuthPrincipal principal, LocationFixRequest fix) {
        RideRequestEntity ride = driversRide(rideId, principal, "driver_arriving");
        TripLocationSettings rules = settings.tripLocation(ride.getCityCode(), ride.getTenantId());
        ResolvedPosition position = positionResolver.resolve(ride, fix, rules.maxAgeSeconds());
        Integer distance = position.known()
                ? TripLocationRules.distanceMeters(position.lat(), position.lng(), ride.getPickupLat(), ride.getPickupLng())
                : null;
        return rideService.driverArriving(rideId, TripLocationMetadata.of(position, distance,
                rules.arrivalRadiusMeters(), rules.enforce(), fix, TripConstants.OUTCOME_PROCEEDED));
    }

    /**
     * DRIVER_ARRIVING -> DRIVER_AT_PICKUP, subject to the pickup radius.
     *
     * @throws RideRuleException 403 not the assigned driver, 409 wrong status, 422 RIDE_NOT_AT_PICKUP /
     *         RIDE_LOCATION_REQUIRED / RIDE_LOCATION_OVERRIDE_NOT_ALLOWED when the check is enforced
     */
    public RideRequestEntity driverArrived(String rideId, AuthPrincipal principal, LocationFixRequest fix) {
        RideRequestEntity ride = driversRide(rideId, principal, "driver_at_pickup");
        TripLocationSettings rules = settings.tripLocation(ride.getCityCode(), ride.getTenantId());
        ResolvedPosition position = positionResolver.resolve(ride, fix, rules.maxAgeSeconds());
        LocationOverrideReason reason = fix != null ? fix.overrideReason() : null;
        TripLocationRules.Result check = TripLocationRules.check(TripLocationRules.Target.PICKUP, position,
                ride.getPickupLat(), ride.getPickupLng(), rules, reason);
        Map<String, Object> metadata = metadata(position, check, rules, fix);
        if (check.refused()) {
            refuse(ride, TripConstants.EVENT_ARRIVAL_REFUSED, metadata, check.refusal());
        }
        logOutcome(rideId, "arrival", metadata);
        // HTTP call to Pricing for the waiting rate: before the lock and transaction; 0 when Pricing cannot answer.
        BigDecimal waitingRate = waitingRateResolver.rateFor(ride);
        return rideService.driverArrivedAtPickup(rideId, metadata, r -> {
            r.setArrivalDistanceMeters(check.distanceMeters());
            if (!position.known() && reason != null) {
                r.setLocationOverrideReason(reason.name());
            }
        }, waitingRate);
    }

    /** Verifies the pickup OTP and starts the trip (RideService.startRide); the position is only logged. */
    public RideRequestEntity startRide(String rideId, String otp, AuthPrincipal principal, LocationFixRequest fix) {
        RideRequestEntity ride = rideService.getRide(rideId);
        RideParticipants.requireAssignedDriver(ride, principal);
        if (!STARTABLE.contains(ride.getStatus())) {
            throw RideRuleException.invalidState("The trip cannot be started while the ride is " + ride.getStatus() + ".");
        }
        TripLocationSettings rules = settings.tripLocation(ride.getCityCode(), ride.getTenantId());
        ResolvedPosition position = positionResolver.resolve(ride, fix, rules.maxAgeSeconds());
        Integer distance = position.known()
                ? TripLocationRules.distanceMeters(position.lat(), position.lng(), ride.getPickupLat(), ride.getPickupLng())
                : null;
        return rideService.startRide(rideId, otp, TripLocationMetadata.of(position, distance,
                rules.arrivalRadiusMeters(), rules.enforce(), fix, TripConstants.OUTCOME_PROCEEDED));
    }

    /**
     * RIDE_STARTED -> RIDE_COMPLETED -> PAYMENT_PENDING at the estimated fare, subject to the drop radius.
     *
     * @param driverFinalFare what the app sent as {@code finalFare}; ignored (logged only)
     * @throws RideRuleException 403 not the assigned driver, 409 wrong status, 409 EARLY_DROP_CONFIRMATION_REQUIRED
     *         (too far from the drop, enforced: the driver must request an early drop), 422 RIDE_LOCATION_REQUIRED /
     *         RIDE_LOCATION_OVERRIDE_NOT_ALLOWED, 409 RIDE_FARE_UNAVAILABLE (no estimate and Pricing cannot quote one)
     */
    public RideRequestEntity completeRide(String rideId, BigDecimal driverFinalFare, AuthPrincipal principal,
                                          LocationFixRequest fix) {
        RideRequestEntity ride = driversRide(rideId, principal, "ride_completed");
        TripLocationSettings rules = settings.tripLocation(ride.getCityCode(), ride.getTenantId());
        ResolvedPosition position = positionResolver.resolve(ride, fix, rules.maxAgeSeconds());
        LocationOverrideReason reason = fix != null ? fix.overrideReason() : null;
        TripLocationRules.Result check = TripLocationRules.check(TripLocationRules.Target.DROP, position,
                ride.getDropLat(), ride.getDropLng(), rules, reason);
        Map<String, Object> metadata = metadata(position, check, rules, fix);
        if (driverFinalFare != null) {
            metadata.put(TripConstants.META_IGNORED_FINAL_FARE, driverFinalFare);
        }
        if (check.refused()) {
            refuse(ride, TripConstants.EVENT_COMPLETION_REFUSED, metadata, check.refusal());
        }
        // HTTP call to Pricing when the ride has no estimate: outside the ride lock and the transaction (409 if none).
        boolean requoted = TripFareResolver.needsRequote(ride);
        BigDecimal fare = fareResolver.chargeableFare(ride);
        if (requoted) {
            metadata.put(TripConstants.META_FARE_REQUOTED, true);
        }
        logOutcome(rideId, "completion", metadata);
        // Completed without a usable position on the strength of an override reason: nobody confirmed the drop point,
        // so the ride is completed but opens a dispute (COMPLETED_WITH_OVERRIDE) for operations to review.
        boolean overrideDispute = !position.known() && reason != null;
        RideRequestEntity completed = rideService.completeRide(rideId, fare, metadata, r -> {
            if (r.getEstimatedFare() == null) {
                r.setEstimatedFare(fare);
            }
            r.setCompletionDistanceMeters(check.distanceMeters());
            if (position.known()) {
                r.setActualDropLat(position.lat());
                r.setActualDropLng(position.lng());
            } else if (reason != null) {
                r.setLocationOverrideReason(reason.name());
            }
            if (overrideDispute) {
                RideDisputes.open(r, DisputeReason.COMPLETED_WITH_OVERRIDE, rideService.clock().instant());
            }
        });
        if (overrideDispute) {
            rideDisputes.notifyOpened(completed);
        }
        return completed;
    }

    /** The ride, once the caller is its assigned driver and {@code event} can fire from its status. */
    private RideRequestEntity driversRide(String rideId, AuthPrincipal principal, String event) {
        RideRequestEntity ride = rideService.getRide(rideId);
        RideParticipants.requireAssignedDriver(ride, principal);
        if (stateMachine.safeTransition(ride.getStatus(), event).isEmpty()) {
            throw RideRuleException.invalidState("This step is not possible while the ride is " + ride.getStatus() + ".");
        }
        return ride;
    }

    private static Map<String, Object> metadata(ResolvedPosition position, TripLocationRules.Result check,
                                                TripLocationSettings rules, LocationFixRequest fix) {
        String outcome = check.refused() ? TripConstants.OUTCOME_REFUSED
                : check.overridden() ? TripConstants.OUTCOME_OVERRIDDEN : TripConstants.OUTCOME_PROCEEDED;
        Map<String, Object> metadata = TripLocationMetadata.of(position, check.distanceMeters(), check.radiusMeters(),
                rules.enforce(), fix, outcome);
        if (check.refused()) {
            metadata.put(TripConstants.META_ERROR_CODE, check.refusal().getErrorCode());
        }
        return metadata;
    }

    /** Writes the refused attempt to the lifecycle log (no status change) and throws the refusal. */
    private void refuse(RideRequestEntity ride, String event, Map<String, Object> metadata, RideRuleException refusal) {
        lifecycleLogger.log(ride.getId(), event, ride.getStatus(), null, ride.getDriverId(),
                TripConstants.ACTOR_ROLE_DRIVER, metadata, ride.getDriverId());
        log.info("Ride {} {} refused: {}", ride.getId(), event, refusal.getErrorCode());
        throw refusal;
    }

    private static void logOutcome(String rideId, String step, Map<String, Object> metadata) {
        log.info("Ride {} {} {}: distance={}m radius={}m source={}", rideId, step,
                metadata.get(TripConstants.META_OUTCOME), metadata.get(TripConstants.META_DISTANCE_METERS),
                metadata.get(TripConstants.META_RADIUS_METERS), metadata.get(TripConstants.META_POSITION_SOURCE));
    }
}
