package com.rider.rideservice.service;

import com.railcab.resilient.TenantIdPropagation;
import com.rider.rideservice.client.CustomerPhoneClient;
import com.rider.rideservice.client.NmsServiceClient;
import com.rider.rideservice.client.dto.NotificationRequest;
import com.rider.rideservice.model.DisputeReason;
import com.rider.rideservice.model.DisputeStatus;
import org.springframework.beans.factory.annotation.Autowired;
import java.util.Optional;
import com.rider.rideservice.config.EarlyDropSettings;
import com.rider.rideservice.config.RideSettings;
import com.rider.rideservice.config.TripLocationSettings;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.EarlyDropTimeoutAction;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.shared.Money;
import com.rider.rideservice.shared.exception.RideErrorCodes;
import com.rider.rideservice.shared.exception.RideRuleException;
import com.rider.rideservice.statemachine.RideStateMachine;
import com.rider.rideservice.trip.DriverPositionResolver;
import com.rider.rideservice.trip.ResolvedPosition;
import com.rider.rideservice.trip.RideParticipants;
import com.rider.rideservice.trip.TripConstants;
import com.rider.rideservice.trip.TripLocationMetadata;
import com.rider.rideservice.trip.TripLocationRules;
import com.rider.rideservice.trip.dto.EarlyDropRequest;
import com.rider.rideservice.websocket.RideEventMessage;
import com.rider.rideservice.websocket.RideEventPublisher;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Early drop with customer approval (contract section 7.3). The driver asks to end the trip where it is
 * (RIDE_STARTED -> EARLY_DROP_REQUESTED); the customer accepts (-> RIDE_COMPLETED -> PAYMENT_PENDING, exactly as a
 * normal completion, charging the original estimate: no fare recompute) or declines (-> back to RIDE_STARTED). An
 * unanswered request is decided by {@link #applyTimeouts()} with the city's {@code ride.earlyDrop.timeoutAction}.
 * <p>
 * Escalation (docs/RIDE_FLOW_FIXES_2026-11.md, B6/F3): the request goes to the customer by push, in-app and SMS; an
 * automated confirmation call follows ({@link EarlyDropVoiceCallService}); its answer arrives on
 * {@code nms-voice-responses} ({@link #acceptByCall} for "1", {@link #escalate} for "2"); ESCALATE, the default timeout
 * action, completes the ride with an OPEN dispute for operations.
 * <p>
 * Every decision is taken under the ride's lock and validated against the state machine, so a second answer, a late
 * timeout or a concurrent instance finds the ride already decided: users get 409 {@code RIDE_INVALID_STATE}, the sweep
 * skips it. Positions and a missing fare ({@link TripFareResolver}) are resolved before any transaction (HTTP calls).
 * <p>
 * Nothing leaves the service before the decision commits: WebSocket frames are relayed after commit
 * ({@code WebSocketRelayPublisher}) and NMS pushes are rows of the transactional outbox ({@code NmsServiceClient}), so
 * the loser of a concurrent decision (lock or optimistic-lock failure) rolls back with nothing published.
 */
@Service
@Slf4j
public class EarlyDropService {

    private final RideService rideService;
    private final RideRequestRepository rideRequestRepository;
    private final RideStateMachine stateMachine;
    private final RideLockService rideLockService;
    private final RideLifecycleLogger lifecycleLogger;
    private final RideEventPublisher eventPublisher;
    private final NmsServiceClient nmsServiceClient;
    private final RideSettings settings;
    private final DriverPositionResolver positionResolver;
    private final Clock clock;
    private final TransactionTemplate transaction;
    private final TripFareResolver fareResolver;
    private final CustomerPhoneClient customerPhoneClient;
    private final RideDisputes rideDisputes;

    /** Without a customer phone lookup (no SMS recipient); disputes are opened through a local {@link RideDisputes}. */
    public EarlyDropService(RideService rideService, RideRequestRepository rideRequestRepository,
                            RideStateMachine stateMachine, RideLockService rideLockService,
                            RideLifecycleLogger lifecycleLogger, RideEventPublisher eventPublisher,
                            NmsServiceClient nmsServiceClient, RideSettings settings,
                            DriverPositionResolver positionResolver, Clock clock,
                            PlatformTransactionManager transactionManager, TripFareResolver fareResolver) {
        this(rideService, rideRequestRepository, stateMachine, rideLockService, lifecycleLogger, eventPublisher,
                nmsServiceClient, settings, positionResolver, clock, transactionManager, fareResolver,
                customerId -> Optional.empty(), new RideDisputes(rideService, eventPublisher));
    }

    /**
     * @param customerPhoneClient the customer's phone, for the SMS of the request (best-effort, looked up before any
     *                            transaction)
     * @param rideDisputes        opens and announces the dispute of an escalated early drop
     */
    @Autowired
    public EarlyDropService(RideService rideService, RideRequestRepository rideRequestRepository,
                            RideStateMachine stateMachine, RideLockService rideLockService,
                            RideLifecycleLogger lifecycleLogger, RideEventPublisher eventPublisher,
                            NmsServiceClient nmsServiceClient, RideSettings settings,
                            DriverPositionResolver positionResolver, Clock clock,
                            PlatformTransactionManager transactionManager, TripFareResolver fareResolver,
                            CustomerPhoneClient customerPhoneClient, RideDisputes rideDisputes) {
        this.customerPhoneClient = customerPhoneClient;
        this.rideDisputes = rideDisputes;
        this.rideService = rideService;
        this.rideRequestRepository = rideRequestRepository;
        this.stateMachine = stateMachine;
        this.rideLockService = rideLockService;
        this.lifecycleLogger = lifecycleLogger;
        this.eventPublisher = eventPublisher;
        this.nmsServiceClient = nmsServiceClient;
        this.settings = settings;
        this.positionResolver = positionResolver;
        this.clock = clock;
        this.transaction = new TransactionTemplate(transactionManager);
        this.fareResolver = fareResolver;
    }

    /**
     * The assigned driver asks to end the trip here.
     *
     * @throws RideRuleException 403 not the assigned driver, 409 {@code RIDE_INVALID_STATE} unless RIDE_STARTED
     */
    public RideRequestEntity request(String rideId, AuthPrincipal principal, EarlyDropRequest body) {
        RideRequestEntity ride = rideService.getRide(rideId);
        RideParticipants.requireAssignedDriver(ride, principal);
        requireStatus(ride, RideStatus.RIDE_STARTED, "An early drop can only be requested during the trip");
        TripLocationSettings rules = settings.tripLocation(ride.getCityCode(), ride.getTenantId());
        EarlyDropSettings earlyDrop = settings.earlyDrop(ride.getCityCode(), ride.getTenantId());
        ResolvedPosition position = positionResolver.resolve(ride, body != null ? body.fix() : null, rules.maxAgeSeconds());
        Integer distance = position.known()
                ? TripLocationRules.distanceMeters(position.lat(), position.lng(), ride.getDropLat(), ride.getDropLng())
                : null;
        Instant now = clock.instant();
        Instant expiresAt = now.plusSeconds(Math.max(1, earlyDrop.confirmTimeoutSeconds()));
        Map<String, Object> metadata = TripLocationMetadata.of(position, distance, rules.completionRadiusMeters(),
                rules.enforce(), body != null ? body.fix() : null, TripConstants.OUTCOME_PROCEEDED);
        metadata.put(TripConstants.META_EXPIRES_AT, expiresAt.toString());
        if (body != null && body.reason() != null && !body.reason().isBlank()) {
            metadata.put(TripConstants.META_REASON, body.reason().trim());
        }
        // HTTP call to the customer service, before the lock and transaction; no phone just means no SMS.
        String customerPhone = customerPhoneClient.findCustomerPhone(ride.getCustomerId()).orElse(null);

        RideRequestEntity saved = inTransaction(() -> rideLockService.withLock(rideId, () -> {
            RideRequestEntity r = rideService.getRide(rideId);
            RideStatus from = r.getStatus();
            RideStatus to = transitionOrConflict(from, TripConstants.EVENT_EARLY_DROP_REQUESTED);
            r.setStatus(to);
            r.setEarlyDropRequestedAt(now);
            r.setEarlyDropExpiresAt(expiresAt);
            r.setEarlyDropVoiceCallAt(null);
            r.setActualDropLat(position.lat());
            r.setActualDropLng(position.lng());
            r.setCompletionDistanceMeters(distance);
            if (!position.known() && body != null && body.overrideReason() != null) {
                r.setLocationOverrideReason(body.overrideReason().name());
            }
            RideRequestEntity s = rideRequestRepository.save(r);
            lifecycleLogger.log(rideId, TripConstants.EVENT_EARLY_DROP_REQUESTED, from, to, r.getDriverId(),
                    TripConstants.ACTOR_ROLE_DRIVER, metadata, r.getDriverId());
            eventPublisher.publish(RideEventMessage.builder().event(TripConstants.WS_EARLY_DROP_REQUESTED)
                    .rideId(rideId).status(to.name()).earlyDropExpiresAt(expiresAt)
                    .dropLat(position.lat()).dropLng(position.lng()).finalFare(s.money(s.getEstimatedFare())).build());
            // Push, in-app and an SMS (B6): the customer must hear about it even with the app closed.
            notify(s, s.getCustomerId(), s.getDriverId(), TripConstants.NMS_EARLY_DROP_REQUESTED,
                    earlyDropVariables(s, expiresAt), RideNotificationConstants.CHANNELS_PUSH_IN_APP_SMS, customerPhone);
            return s;
        }));
        log.info("Ride {} early drop requested by driver {} ({} m from drop, answer by {})", rideId,
                saved.getDriverId(), distance, expiresAt);
        return saved;
    }

    /**
     * The customer accepts: the ride completes at the estimated fare (re-quoted first when the ride has none).
     *
     * @throws RideRuleException 409 {@code RIDE_FARE_UNAVAILABLE} when the ride has no estimate and Pricing cannot
     *         quote one (the request stays open)
     */
    public RideRequestEntity accept(String rideId, AuthPrincipal principal) {
        RideRequestEntity ride = customersPendingRide(rideId, principal);
        Money fare = ride.money(fareResolver.chargeableFare(ride));
        return inTransaction(() -> acceptNow(rideId, false, ride.getCustomerId(), TripConstants.ACTOR_ROLE_CUSTOMER, fare));
    }

    /** The customer declines: the trip goes on (back to RIDE_STARTED). */
    public RideRequestEntity decline(String rideId, AuthPrincipal principal) {
        RideRequestEntity ride = customersPendingRide(rideId, principal);
        return inTransaction(() -> declineNow(rideId, false, ride.getCustomerId(), TripConstants.ACTOR_ROLE_CUSTOMER));
    }

    /**
     * The customer pressed 1 on the automated confirmation call: accepted through the same path as the app's accept,
     * as the ride's customer.
     *
     * @throws RideRuleException 409 {@code RIDE_INVALID_STATE} when the request was already decided, 409
     *         {@code RIDE_FARE_UNAVAILABLE} when no fare can be found (the request stays open)
     */
    public RideRequestEntity acceptByCall(String rideId) {
        RideRequestEntity ride = rideService.getRide(rideId);
        requireStatus(ride, RideStatus.EARLY_DROP_REQUESTED, "There is no early drop waiting for an answer");
        Money fare = ride.money(fareResolver.chargeableFare(ride));
        return inTransaction(() -> acceptNow(rideId, false, ride.getCustomerId(), TripConstants.ACTOR_ROLE_CUSTOMER, fare));
    }

    /**
     * Ends a pending early drop at the chargeable fare with an OPEN dispute ({@code reason}): the customer disputed it on
     * the confirmation call, or did not answer and the city escalates.
     *
     * @throws RideRuleException 409 {@code RIDE_INVALID_STATE} when the request was already decided, 409
     *         {@code RIDE_FARE_UNAVAILABLE} when no fare can be found (the request stays open)
     */
    public RideRequestEntity escalate(String rideId, DisputeReason reason, String actorId, String actorRole) {
        RideRequestEntity ride = rideService.getRide(rideId);
        requireStatus(ride, RideStatus.EARLY_DROP_REQUESTED, "There is no early drop waiting for an answer");
        Money fare = ride.money(fareResolver.chargeableFare(ride));
        RideRequestEntity escalated = inTransaction(() -> escalateNow(rideId, reason, actorId, actorRole, fare));
        log.info("Ride {} early drop escalated to a dispute ({})", rideId, reason);
        return escalated;
    }

    /**
     * Decides every early drop whose answer time has passed with its city's {@code ride.earlyDrop.timeoutAction}
     * (ACCEPT, REJECT, or ESCALATE: completed with an OPEN dispute {@code EARLY_DROP_TIMEOUT}). Run by
     * {@link EarlyDropTimeoutScheduler} under a ShedLock; also safe without one (each ride is decided under its lock
     * and only while still EARLY_DROP_REQUESTED). A failure on one ride is logged and the rest still run; a ride to
     * auto-accept or escalate whose fare cannot be found yet stays requested and is tried again on the next run.
     *
     * @return how many rides were decided
     */
    public int applyTimeouts() {
        List<RideRequestEntity> due = rideRequestRepository.findEarlyDropsDue(clock.instant(),
                TripConstants.EARLY_DROP_SWEEP_BATCH);
        int decided = 0;
        for (RideRequestEntity ride : due) {
            // The sweep has no caller: carry the ride's organization to NMS like a request would.
            if (ride.getTenantId() != null) {
                MDC.put(TenantIdPropagation.MDC_KEY, ride.getTenantId());
            }
            try {
                EarlyDropTimeoutAction action = settings.earlyDrop(ride.getCityCode(), ride.getTenantId()).timeoutAction();
                switch (action) {
                    case ACCEPT -> {
                        Money fare = ride.money(fareResolver.chargeableFare(ride));
                        inTransaction(() -> acceptNow(ride.getId(), true, TripConstants.ACTOR_SYSTEM,
                                TripConstants.ACTOR_SYSTEM, fare));
                    }
                    case ESCALATE -> {
                        Money fare = ride.money(fareResolver.chargeableFare(ride));
                        inTransaction(() -> escalateNow(ride.getId(), DisputeReason.EARLY_DROP_TIMEOUT,
                                TripConstants.ACTOR_SYSTEM, TripConstants.ACTOR_SYSTEM, fare));
                    }
                    case REJECT -> inTransaction(() -> declineNow(ride.getId(), true, TripConstants.ACTOR_SYSTEM,
                            TripConstants.ACTOR_SYSTEM));
                }
                decided++;
            } catch (RideRuleException e) {
                if (RideErrorCodes.RIDE_FARE_UNAVAILABLE.equals(e.getErrorCode())) {
                    log.warn("Early drop of ride {} not decided: no fare yet; retried on the next run", ride.getId());
                } else {
                    log.debug("Early drop of ride {} was already decided", ride.getId());
                }
            } catch (OptimisticLockingFailureException e) {
                log.debug("Early drop of ride {} was decided concurrently", ride.getId());
            } catch (RuntimeException e) {
                log.error("Could not apply the early-drop timeout to ride {}: {}", ride.getId(), e.getMessage(), e);
            } finally {
                MDC.remove(TenantIdPropagation.MDC_KEY);
            }
        }
        return decided;
    }

    /** Completes the ride at {@code chargeable} (resolved before the transaction), storing it as the estimate when none. */
    private RideRequestEntity acceptNow(String rideId, boolean automatic, String actorId, String actorRole,
                                        Money chargeable) {
        String event = automatic ? TripConstants.EVENT_EARLY_DROP_AUTO_ACCEPTED : TripConstants.EVENT_EARLY_DROP_ACCEPTED;
        RideEventMessage frame = RideEventMessage.builder()
                .event(automatic ? TripConstants.WS_EARLY_DROP_AUTO_ACCEPTED : TripConstants.WS_EARLY_DROP_ACCEPTED)
                .rideId(rideId).status(RideStatus.RIDE_COMPLETED.name()).finalFare(chargeable).build();
        RideRequestEntity completed = completeEarlyDrop(rideId, event, actorId, actorRole, chargeable.value(), frame, null);
        notify(completed, completed.getDriverId(), actorId, TripConstants.NMS_EARLY_DROP_ACCEPTED,
                Map.of("automatic", String.valueOf(automatic)));
        return completed;
    }

    /**
     * Completes the ride at {@code chargeable} with an OPEN dispute: RIDE_DISPUTE_OPENED frame (just before
     * RIDE_COMPLETED) and push to the customer, EARLY_DROP_ACCEPTED (automatic, disputed) to the driver, who may end the
     * trip. A wallet ride then waits for operations ({@link RideWalletSettlementService} skips OPEN disputes).
     */
    private RideRequestEntity escalateNow(String rideId, DisputeReason reason, String actorId, String actorRole,
                                          Money chargeable) {
        Instant openedAt = clock.instant();
        RideEventMessage frame = RideEventMessage.builder().event(RideNotificationConstants.EVENT_RIDE_DISPUTE_OPENED)
                .rideId(rideId).status(RideStatus.RIDE_COMPLETED.name()).finalFare(chargeable)
                .disputeStatus(DisputeStatus.OPEN.name()).reason(reason.name()).build();
        RideRequestEntity completed = completeEarlyDrop(rideId, RideDisputeConstants.EVENT_EARLY_DROP_ESCALATED,
                actorId, actorRole, chargeable.value(), frame, r -> RideDisputes.open(r, reason, openedAt));
        rideService.notifyRide(completed, RideNotificationConstants.EVENT_RIDE_DISPUTE_OPENED,
                Map.of(RideNotificationConstants.VAR_REASON, reason.name()), RideNotificationConstants.CHANNELS_PUSH_IN_APP);
        notify(completed, completed.getDriverId(), actorId, TripConstants.NMS_EARLY_DROP_ACCEPTED,
                Map.of("automatic", "true", "disputeStatus", DisputeStatus.OPEN.name()));
        return completed;
    }

    /** The shared completion of an accepted or escalated early drop through {@link RideService#finishTrip}. */
    private RideRequestEntity completeEarlyDrop(String rideId, String event, String actorId, String actorRole,
                                                BigDecimal chargeable, RideEventMessage leadingFrame,
                                                java.util.function.Consumer<RideRequestEntity> extraUpdate) {
        RideRequestEntity current = rideService.getRide(rideId);
        transitionOrConflict(current.getStatus(), event);
        BigDecimal fare = Money.scale(chargeable);
        Map<String, Object> metadata = new HashMap<>();
        metadata.put(TripConstants.META_OUTCOME, event);
        if (current.getEstimatedFare() == null) {
            metadata.put(TripConstants.META_FARE_REQUOTED, true);
        }
        try {
            // finishTrip re-validates the state under the ride's lock, so a concurrent decision fails here.
            return rideService.finishTrip(rideId, new TripCompletion(event, actorId, actorRole, fare,
                    metadata, r -> {
                        if (r.getEstimatedFare() == null) {
                            r.setEstimatedFare(fare);
                        }
                        if (extraUpdate != null) {
                            extraUpdate.accept(r);
                        }
                    }, leadingFrame));
        } catch (IllegalStateException e) {
            throw RideRuleException.invalidState("This early drop has already been answered.");
        }
    }

    private RideRequestEntity declineNow(String rideId, boolean automatic, String actorId, String actorRole) {
        String event = automatic ? TripConstants.EVENT_EARLY_DROP_AUTO_DECLINED : TripConstants.EVENT_EARLY_DROP_DECLINED;
        return rideLockService.withLock(rideId, () -> {
            RideRequestEntity r = rideService.getRide(rideId);
            RideStatus from = r.getStatus();
            RideStatus to = transitionOrConflict(from, event);
            r.setStatus(to);
            r.setEarlyDropRequestedAt(null);
            r.setEarlyDropExpiresAt(null);
            r.setEarlyDropVoiceCallAt(null);
            r.setActualDropLat(null);
            r.setActualDropLng(null);
            r.setCompletionDistanceMeters(null);
            RideRequestEntity saved = rideRequestRepository.save(r);
            lifecycleLogger.log(rideId, event, from, to, actorId, actorRole, null, r.getDriverId());
            eventPublisher.publish(RideEventMessage.builder()
                    .event(automatic ? TripConstants.WS_EARLY_DROP_AUTO_DECLINED : TripConstants.WS_EARLY_DROP_DECLINED)
                    .rideId(rideId).status(to.name()).build());
            notify(saved, saved.getDriverId(), actorId, TripConstants.NMS_EARLY_DROP_DECLINED,
                    Map.of("automatic", String.valueOf(automatic)));
            return saved;
        });
    }

    private RideRequestEntity customersPendingRide(String rideId, AuthPrincipal principal) {
        RideRequestEntity ride = rideService.getRide(rideId);
        RideParticipants.requireRideCustomer(ride, principal);
        requireStatus(ride, RideStatus.EARLY_DROP_REQUESTED, "There is no early drop waiting for an answer");
        return ride;
    }

    private static void requireStatus(RideRequestEntity ride, RideStatus expected, String what) {
        if (ride.getStatus() != expected) {
            throw RideRuleException.invalidState(what + " (the ride is " + ride.getStatus() + ").");
        }
    }

    private RideStatus transitionOrConflict(RideStatus from, String event) {
        return stateMachine.safeTransition(from, event).orElseThrow(() ->
                RideRuleException.invalidState("This is not possible while the ride is " + from + "."));
    }

    private <T> T inTransaction(java.util.function.Supplier<T> work) {
        return transaction.execute(status -> work.get());
    }

    /**
     * Variables of EARLY_DROP_REQUESTED: {@code earlyDropExpiresAt} (contract name) and {@code expiresAt} (kept for
     * templates written before it), and {@code finalFare} when the ride has an estimate.
     */
    private static Map<String, String> earlyDropVariables(RideRequestEntity ride, Instant expiresAt) {
        Map<String, String> variables = new LinkedHashMap<>();
        variables.put(TripConstants.META_EXPIRES_AT, expiresAt.toString());
        variables.put(RideNotificationConstants.VAR_EARLY_DROP_EXPIRES_AT, expiresAt.toString());
        if (ride.getEstimatedFare() != null) {
            variables.put(TripConstants.META_FINAL_FARE, ride.getEstimatedFare().toPlainString());
        }
        return variables;
    }

    private void notify(RideRequestEntity ride, String recipientId, String triggeringUserId, String event,
                        Map<String, String> variables) {
        notify(ride, recipientId, triggeringUserId, event, variables, null, null);
    }

    /**
     * NMS push with the ride's origin (rider-ride, entity RIDE); never fails the decision that triggered it.
     *
     * @param channels NMS channel names to use, null for every channel with a template
     * @param toPhone  SMS recipient, null for none
     */
    private void notify(RideRequestEntity ride, String recipientId, String triggeringUserId, String event,
                        Map<String, String> variables, List<String> channels, String toPhone) {
        if (recipientId == null) {
            return;
        }
        try {
            Map<String, String> vars = new HashMap<>(variables);
            vars.put("rideId", ride.getId());
            nmsServiceClient.notify(NotificationRequest.builder()
                    .event(event)
                    .variables(vars)
                    .userIds(List.of(recipientId))
                    .toPhone(toPhone)
                    .sourceService(RideNotificationConstants.NMS_SOURCE_SERVICE)
                    .eventCode(event)
                    .triggeringUserId(triggeringUserId)
                    .entityType(RideNotificationConstants.NMS_ENTITY_TYPE_RIDE)
                    .entityId(ride.getId())
                    .channels(channels)
                    .build());
        } catch (RuntimeException e) {
            log.warn("Could not queue NMS {} for ride {}: {}", event, ride.getId(), e.getMessage());
        }
    }
}
