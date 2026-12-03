package com.rider.rideservice.service;

import com.railcab.resilient.TenantIdPropagation;
import com.rider.rideservice.events.VoiceResponseEvent;
import com.rider.rideservice.events.VoiceResponseConstants;
import com.rider.rideservice.model.DisputeReason;
import com.rider.rideservice.repository.RideInboxRepository;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.shared.exception.NotFoundException;
import com.rider.rideservice.shared.exception.RideErrorCodes;
import com.rider.rideservice.shared.exception.RideRuleException;
import com.rider.rideservice.trip.TripConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;

import com.rider.rideservice.entity.RideRequestEntity;

import java.time.Clock;
import java.util.Optional;

/**
 * Acts on the customer's answer to the early-drop confirmation call ({@code nms-voice-responses}, contract section 4):
 * digit {@code 1} accepts the early drop as the customer ({@link EarlyDropService#acceptByCall}), digit {@code 2} ends it
 * with an OPEN dispute {@code EARLY_DROP_DISPUTED_BY_CALL} ({@link EarlyDropService#escalate}); anything else (no
 * answer, failed call, another digit) leaves the request to its timeout. Only messages carrying a digit are considered
 * (one call also produces status messages); a message whose {@code tenantId} is set and differs from the ride's
 * organization is ignored.
 * <p>
 * Idempotent on {@code eventId} through the {@code ride_inbox_events} inbox: an event already recorded is skipped, and
 * it is recorded once acted on (or once it turned out there was nothing to do). A replay after a crash between the
 * decision and the record finds the request already decided (409, recorded and skipped), so it never decides twice.
 * A ride whose fare cannot be found yet is left unrecorded and the exception is rethrown, so Kafka redelivers it.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class EarlyDropVoiceAnswerService {

    private final EarlyDropService earlyDropService;
    private final RideInboxRepository inbox;
    private final RideRequestRepository rideRequestRepository;
    private final Clock clock;

    /**
     * @return true when the answer changed the ride, false when it was a duplicate, not for a ride early drop, or nothing
     *         to act on
     */
    public boolean handle(VoiceResponseEvent event) {
        if (!event.isRideEarlyDropAnswer()) {
            log.debug("Voice response {} is not an early-drop answer; ignored", event.eventId());
            return false;
        }
        if (!event.hasDigit()) {
            // A status message (NO_ANSWER, FAILED, a plain ANSWERED): nothing to decide, the timeout applies.
            log.info("Voice response {} for ride {} has no digit (outcome {}); left to the timeout", event.eventId(),
                    event.entityId(), event.outcome());
            return false;
        }
        if (inbox.contains(event.eventId())) {
            log.info("Voice response {} already handled; skipped", event.eventId());
            return false;
        }
        String rideId = event.entityId();
        Optional<RideRequestEntity> ride = rideRequestRepository.findById(rideId);
        if (ride.isPresent() && !sameTenant(event.tenantId(), ride.get().getTenantId())) {
            log.warn("Voice response {} names organization {} but ride {} belongs to another; ignored", event.eventId(),
                    event.tenantId(), rideId);
            record(event);
            return false;
        }
        ride.map(RideRequestEntity::getTenantId).ifPresent(tenant -> MDC.put(TenantIdPropagation.MDC_KEY, tenant));
        try {
            boolean changed = decide(event, rideId);
            record(event);
            return changed;
        } finally {
            MDC.remove(TenantIdPropagation.MDC_KEY);
        }
    }

    /**
     * A ride that belongs to an organization needs an answer naming that same organization: an answer with no
     * organization is not trusted (NMS takes it from the call it placed, so a real answer always carries one). A ride of no
     * organization (legacy data) can only be answered by an answer of no organization.
     */
    static boolean sameTenant(String eventTenant, String rideTenant) {
        boolean eventHasTenant = eventTenant != null && !eventTenant.isBlank();
        boolean rideHasTenant = rideTenant != null && !rideTenant.isBlank();
        if (!rideHasTenant) {
            return !eventHasTenant;
        }
        return eventHasTenant && eventTenant.trim().equals(rideTenant);
    }

    private boolean decide(VoiceResponseEvent event, String rideId) {
        try {
            if (VoiceResponseConstants.DIGIT_ACCEPT.equals(event.digit())) {
                earlyDropService.acceptByCall(rideId);
                log.info("Ride {} early drop accepted on the confirmation call", rideId);
                return true;
            }
            if (VoiceResponseConstants.DIGIT_DISPUTE.equals(event.digit())) {
                earlyDropService.escalate(rideId, DisputeReason.EARLY_DROP_DISPUTED_BY_CALL, TripConstants.ACTOR_SYSTEM,
                        TripConstants.ACTOR_SYSTEM);
                return true;
            }
            log.info("Ride {} confirmation call ended without a decision (outcome {}); left to the timeout", rideId,
                    event.outcome());
            return false;
        } catch (RideRuleException e) {
            if (RideErrorCodes.RIDE_FARE_UNAVAILABLE.equals(e.getErrorCode())) {
                throw e; // not recorded: redelivered and tried again
            }
            log.info("Ride {} early drop already decided; voice answer {} ignored", rideId, event.eventId());
            return false;
        } catch (NotFoundException e) {
            log.warn("Voice response {} names an unknown ride {}; ignored", event.eventId(), rideId);
            return false;
        }
    }

    private void record(VoiceResponseEvent event) {
        inbox.record(event.eventId(), VoiceResponseConstants.TOPIC, event.entityId(), clock.instant());
    }
}
