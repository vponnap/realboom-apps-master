package com.rider.rideservice.share.service;

import com.rider.rideservice.events.RideLifecycleEvent;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.share.ShareLinkConstants;
import com.rider.rideservice.share.repository.RideShareLinkRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Clock;

/**
 * Ends a ride's share links when the ride reaches an ended status ({@link ShareLinkConstants#ENDED_STATUSES}: completed
 * and after, cancelled, expired, no driver), whichever path changed it (driver, rider, admin, system): their expiry is
 * capped at now + {@code ride.share.endedGraceMinutes}, during which the public read answers {@code ENDED}. Runs after the change commits
 * and in its own transaction; never fails the change that triggered it (the public read also catches up lazily). A ride
 * that goes back to SEARCHING (driver declined or released) keeps its links for the next driver.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ShareLinkEndListener {

    private final RideShareLinkRepository linkRepository;
    private final RideRequestRepository rideRequestRepository;
    private final RideShareLinkService shareLinkService;
    private final Clock clock;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onLifecycleEvent(RideLifecycleEvent event) {
        RideStatus to = parse(event.getToStatus());
        if (to == null || !ShareLinkConstants.ENDED_STATUSES.contains(to) || event.getRideId() == null) {
            return;
        }
        try {
            if (!linkRepository.existsNotEndedForRide(event.getRideId())) {
                return;
            }
            rideRequestRepository.findById(event.getRideId())
                    .ifPresent(ride -> shareLinkService.markRideEnded(ride, clock.instant()));
        } catch (RuntimeException e) {
            log.warn("Could not end the share links of ride {}: {}", event.getRideId(), e.getMessage());
        }
    }

    private static RideStatus parse(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return RideStatus.valueOf(status);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
