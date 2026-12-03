package com.rider.rideservice.service;

import com.railcab.resilient.TenantIdPropagation;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.websocket.RideEventMessage;
import com.rider.rideservice.websocket.RideEventPublisher;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * WAITING_CHARGE_STARTED (docs/RIDE_FLOW_FIXES_2026-11.md, F2): once the ride's free waiting minutes are over and it is
 * still DRIVER_AT_PICKUP, the customer is told once (push + in-app, and a frame of the same name) with {@code rideId}
 * and {@code waitingChargePerMin}. Claimed with a conditional update of {@code waiting_charge_started_notified_at} in the
 * same transaction as the outbox row, so concurrent runs or instances never send it twice. A ride whose rate is 0 (no
 * waiting charge) is marked without a notification.
 */
@Service
@Slf4j
public class WaitingChargeNoticeService {

    /** Most rides one sweep looks at. */
    static final int SWEEP_BATCH = 100;
    private static final long SECONDS_PER_MINUTE = 60;

    private final RideRequestRepository rideRequestRepository;
    private final RideService rideService;
    private final RideEventPublisher eventPublisher;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public WaitingChargeNoticeService(RideRequestRepository rideRequestRepository, RideService rideService,
                                      RideEventPublisher eventPublisher, Clock clock,
                                      PlatformTransactionManager transactionManager) {
        this.rideRequestRepository = rideRequestRepository;
        this.rideService = rideService;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    /**
     * One sweep (run by {@link WaitingChargeScheduler} under a ShedLock). A failure on one ride is logged and the rest
     * still run.
     *
     * @return how many notifications were sent
     */
    public int notifyDue() {
        Instant now = clock.instant();
        int sent = 0;
        List<RideRequestEntity> waiting = rideRequestRepository.findWaitingForChargeNotice(SWEEP_BATCH);
        for (RideRequestEntity ride : waiting) {
            if (!isDue(ride, now)) {
                continue;
            }
            if (ride.getTenantId() != null) {
                MDC.put(TenantIdPropagation.MDC_KEY, ride.getTenantId());
            }
            try {
                if (Boolean.TRUE.equals(transaction.execute(status -> claimAndNotify(ride, now)))) {
                    sent++;
                }
            } catch (RuntimeException e) {
                log.error("Could not send WAITING_CHARGE_STARTED for ride {}: {}", ride.getId(), e.getMessage(), e);
            } finally {
                MDC.remove(TenantIdPropagation.MDC_KEY);
            }
        }
        return sent;
    }

    /** True when the free minutes since arrival are over. */
    static boolean isDue(RideRequestEntity ride, Instant now) {
        if (ride.getArrivedAtPickupAt() == null) {
            return false;
        }
        int free = ride.getFreeWaitingMinutes() == null ? 0 : Math.max(0, ride.getFreeWaitingMinutes());
        return !ride.getArrivedAtPickupAt().plusSeconds(free * SECONDS_PER_MINUTE).isAfter(now);
    }

    private boolean claimAndNotify(RideRequestEntity ride, Instant now) {
        if (rideRequestRepository.claimWaitingChargeNotice(ride.getId(), now) == 0) {
            return false; // already sent, or the trip started / was cancelled meanwhile
        }
        if (ride.getWaitingChargePerMin() == null || ride.getWaitingChargePerMin().signum() <= 0) {
            return false; // no waiting charge for this ride: nothing to announce
        }
        eventPublisher.publish(RideEventMessage.builder().event(RideNotificationConstants.EVENT_WAITING_CHARGE_STARTED)
                .rideId(ride.getId()).status(RideStatus.DRIVER_AT_PICKUP.name())
                .waitingChargePerMin(ride.getWaitingChargePerMin()).build());
        rideService.notifyRide(ride, RideNotificationConstants.EVENT_WAITING_CHARGE_STARTED,
                Map.of(RideNotificationConstants.VAR_WAITING_CHARGE_PER_MIN, ride.getWaitingChargePerMin().toPlainString()),
                RideNotificationConstants.CHANNELS_PUSH_IN_APP);
        return true;
    }
}
