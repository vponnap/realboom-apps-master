package com.rider.rideservice.service;

import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.DisputeReason;
import com.rider.rideservice.model.DisputeStatus;
import com.rider.rideservice.websocket.RideEventMessage;
import com.rider.rideservice.websocket.RideEventPublisher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;

/**
 * Opening a ride dispute (docs/RIDE_FLOW_FIXES_2026-11.md section 4): a ride completed without the customer's approval
 * (early drop escalated by the timeout or by the IVR answer "2", or a completion on a location-override reason) is
 * completed at the chargeable fare with {@code dispute_status = OPEN}; the wallet settlement skips it until operations
 * resolve it ({@link RideDisputeService}). The customer is told with RIDE_DISPUTE_OPENED (push + in-app) and a frame of
 * the same name.
 */
@Component
@RequiredArgsConstructor
public class RideDisputes {

    private final RideService rideService;
    private final RideEventPublisher eventPublisher;

    /** Marks the ride's dispute OPEN with {@code reason} at {@code openedAt}; a ride already disputed keeps its dispute. */
    static void open(RideRequestEntity ride, DisputeReason reason, Instant openedAt) {
        if (ride.getDisputeStatus() != null) {
            return;
        }
        ride.setDisputeStatus(DisputeStatus.OPEN);
        ride.setDisputeReason(reason);
        ride.setDisputeOpenedAt(openedAt);
    }

    /** RIDE_DISPUTE_OPENED frame and push for a ride whose dispute is OPEN; a ride without one is ignored. */
    public void notifyOpened(RideRequestEntity ride) {
        if (ride == null || ride.getDisputeStatus() != DisputeStatus.OPEN || ride.getDisputeReason() == null) {
            return;
        }
        String reason = ride.getDisputeReason().name();
        eventPublisher.publish(RideEventMessage.builder().event(RideNotificationConstants.EVENT_RIDE_DISPUTE_OPENED)
                .rideId(ride.getId()).status(ride.getStatus() != null ? ride.getStatus().name() : null)
                .finalFare(ride.money(RideService.amountDue(ride))).disputeStatus(DisputeStatus.OPEN.name()).reason(reason).build());
        rideService.notifyRide(ride, RideNotificationConstants.EVENT_RIDE_DISPUTE_OPENED,
                Map.of(RideNotificationConstants.VAR_REASON, reason), RideNotificationConstants.CHANNELS_PUSH_IN_APP);
    }
}
