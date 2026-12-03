package com.rider.rideservice.service;

import com.railcab.resilient.TenantIdPropagation;
import com.rider.rideservice.client.CustomerPhoneClient;
import com.rider.rideservice.client.NmsServiceClient;
import com.rider.rideservice.client.dto.NotificationRequest;
import com.rider.rideservice.config.EarlyDropSettings;
import com.rider.rideservice.config.RideSettings;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.trip.TripConstants;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The automated early-drop confirmation call (docs/RIDE_FLOW_FIXES_2026-11.md, F3): when an early-drop request is still
 * unanswered {@code ride.earlyDrop.voiceCallAfterSeconds} after it was made (and its answer time has not passed), NMS is
 * asked once to call the customer (EARLY_DROP_CONFIRM_CALL, channel VOICE, {@code toPhone} = the customer's phone) with
 * {@code rideId}, {@code finalFare} and {@code dropAddress}. The answer comes back on {@code nms-voice-responses}
 * ({@link EarlyDropVoiceAnswerService}).
 * <p>
 * Once per request: the call is claimed with a conditional update of {@code early_drop_voice_call_at} in the same
 * transaction as the outbox row, so concurrent runs or instances never call twice; a new request after a decline gets
 * a new call. A customer without a phone is marked as called (nothing to dial) so the lookup is not repeated.
 */
@Service
@Slf4j
public class EarlyDropVoiceCallService {

    private final RideRequestRepository rideRequestRepository;
    private final RideSettings settings;
    private final CustomerPhoneClient customerPhoneClient;
    private final NmsServiceClient nmsServiceClient;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public EarlyDropVoiceCallService(RideRequestRepository rideRequestRepository, RideSettings settings,
                                     CustomerPhoneClient customerPhoneClient, NmsServiceClient nmsServiceClient,
                                     Clock clock, PlatformTransactionManager transactionManager) {
        this.rideRequestRepository = rideRequestRepository;
        this.settings = settings;
        this.customerPhoneClient = customerPhoneClient;
        this.nmsServiceClient = nmsServiceClient;
        this.clock = clock;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    /**
     * One sweep (run by {@link EarlyDropTimeoutScheduler} under a ShedLock). A failure on one ride is logged and the rest
     * still run.
     *
     * @return how many calls were requested
     */
    public int callDue() {
        Instant now = clock.instant();
        List<RideRequestEntity> pending = rideRequestRepository.findEarlyDropsAwaitingCall(TripConstants.EARLY_DROP_SWEEP_BATCH);
        int called = 0;
        for (RideRequestEntity ride : pending) {
            if (ride.getTenantId() != null) {
                MDC.put(TenantIdPropagation.MDC_KEY, ride.getTenantId());
            }
            try {
                if (isDue(ride, settings.earlyDrop(ride.getCityCode(), ride.getTenantId()), now) && call(ride, now)) {
                    called++;
                }
            } catch (RuntimeException e) {
                log.error("Could not request the early-drop confirmation call for ride {}: {}", ride.getId(),
                        e.getMessage(), e);
            } finally {
                MDC.remove(TenantIdPropagation.MDC_KEY);
            }
        }
        return called;
    }

    /** True when the call is on for the city, its delay has passed and the answer time has not. */
    static boolean isDue(RideRequestEntity ride, EarlyDropSettings rules, Instant now) {
        if (!rules.voiceCallEnabled() || ride.getEarlyDropRequestedAt() == null) {
            return false;
        }
        boolean delayPassed = !ride.getEarlyDropRequestedAt().plusSeconds(rules.voiceCallAfterSeconds()).isAfter(now);
        boolean stillOpen = ride.getEarlyDropExpiresAt() == null || ride.getEarlyDropExpiresAt().isAfter(now);
        return delayPassed && stillOpen;
    }

    private boolean call(RideRequestEntity ride, Instant now) {
        // HTTP lookup before the transaction.
        Optional<String> phone = customerPhoneClient.findCustomerPhone(ride.getCustomerId());
        Boolean requested = transaction.execute(status -> {
            if (rideRequestRepository.claimEarlyDropVoiceCall(ride.getId(), now) == 0) {
                return false; // already called, or the request was decided meanwhile
            }
            if (phone.isEmpty()) {
                log.warn("Ride {} early drop: no customer phone, confirmation call skipped", ride.getId());
                return false;
            }
            Map<String, String> variables = new LinkedHashMap<>();
            variables.put(RideNotificationConstants.VAR_RIDE_ID, ride.getId());
            variables.put(RideNotificationConstants.VAR_FINAL_FARE, RideService.plain(RideService.amountDue(ride)));
            variables.put(RideNotificationConstants.VAR_DROP_ADDRESS, ride.getDropAddress() == null ? "" : ride.getDropAddress());
            nmsServiceClient.notify(NotificationRequest.builder()
                    .event(RideNotificationConstants.EVENT_EARLY_DROP_CONFIRM_CALL)
                    .variables(variables)
                    .userIds(ride.getCustomerId() == null ? List.of() : List.of(ride.getCustomerId()))
                    .toPhone(phone.get())
                    .channels(RideNotificationConstants.CHANNELS_VOICE)
                    .sourceService(RideNotificationConstants.NMS_SOURCE_SERVICE)
                    .eventCode(RideNotificationConstants.EVENT_EARLY_DROP_CONFIRM_CALL)
                    .triggeringUserId(ride.getDriverId())
                    .entityType(RideNotificationConstants.NMS_ENTITY_TYPE_RIDE)
                    .entityId(ride.getId())
                    .build());
            return true;
        });
        if (Boolean.TRUE.equals(requested)) {
            log.info("Ride {} early drop: confirmation call requested", ride.getId());
            return true;
        }
        return false;
    }
}
