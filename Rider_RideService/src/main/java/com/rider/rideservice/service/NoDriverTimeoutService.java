package com.rider.rideservice.service;

import com.railcab.resilient.TenantIdPropagation;
import com.rider.rideservice.config.RideSettingKeys;
import com.rider.rideservice.config.RideSettings;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.shared.exception.BookingException;
import com.rider.rideservice.statemachine.RideStateMachine;
import com.rider.rideservice.trip.TripConstants;
import com.rider.rideservice.websocket.RideEventPublisher;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Ends a driver search nobody accepted in time. A ride still SEARCHING {@code ride.search.noDriverTimeoutSeconds}
 * (per city, default 240 s, 180 to 300) after its search started moves to NO_DRIVER; the customer gets the
 * {@code NO_DRIVER} frame on {@code /topic/rides/{id}} and the {@code NO_DRIVER_FOUND} push, and the lifecycle event
 * (Kafka {@code ride-lifecycle}) makes Rider_DispatchService withdraw every offer still open and free those drivers.
 * <p>
 * Each ride is ended in its own transaction under the ride's lock, after re-reading it: a ride a driver accepted (or the
 * customer cancelled) a moment earlier is left alone, and a second run or instance finds nothing to do, so the sweep is
 * idempotent. Nothing leaves the service before the change commits (frames are relayed after commit, NMS pushes are
 * outbox rows). Run by {@link StaleSearchScheduler} under a ShedLock.
 */
@Service
@Slf4j
public class NoDriverTimeoutService {

    private final RideService rideService;
    private final RideRequestRepository rideRequestRepository;
    private final RideStateMachine stateMachine;
    private final RideLockService rideLockService;
    private final RideLifecycleLogger lifecycleLogger;
    private final RideEventPublisher eventPublisher;
    private final RideSettings settings;
    private final Clock clock;
    private final TransactionTemplate transaction;

    /** @param clock the ride clock (search start and "now" are both read on it) */
    public NoDriverTimeoutService(RideService rideService, RideRequestRepository rideRequestRepository,
                                  RideStateMachine stateMachine, RideLockService rideLockService,
                                  RideLifecycleLogger lifecycleLogger, RideEventPublisher eventPublisher,
                                  RideSettings settings, Clock clock, PlatformTransactionManager transactionManager) {
        this.rideService = rideService;
        this.rideRequestRepository = rideRequestRepository;
        this.stateMachine = stateMachine;
        this.rideLockService = rideLockService;
        this.lifecycleLogger = lifecycleLogger;
        this.eventPublisher = eventPublisher;
        this.settings = settings;
        this.clock = clock;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    /**
     * Ends every search whose city's timeout has passed. One ride failing never stops the others.
     *
     * @return how many rides were moved to NO_DRIVER
     */
    public int expireDueSearches() {
        LocalDateTime now = LocalDateTime.now(clock);
        // No city allows less than the minimum, so older searches are the only candidates.
        List<RideRequestEntity> candidates = rideRequestRepository.findSearchesStartedBefore(
                now.minusSeconds(RideSettingKeys.SEARCH_NO_DRIVER_TIMEOUT_SECONDS_MIN),
                NoDriverTimeoutConstants.SWEEP_BATCH);
        int expired = 0;
        for (RideRequestEntity candidate : candidates) {
            // The sweep has no caller: carry the ride's organization to Config and NMS like a request would.
            if (candidate.getTenantId() != null) {
                MDC.put(TenantIdPropagation.MDC_KEY, candidate.getTenantId());
            }
            try {
                int timeoutSeconds = settings.dispatch(candidate.getCityCode(), candidate.getTenantId())
                        .noDriverTimeoutSeconds();
                if (searchStartedAt(candidate).plusSeconds(timeoutSeconds).isAfter(now)) {
                    continue;
                }
                if (Boolean.TRUE.equals(transaction.execute(status -> expire(candidate.getId(), timeoutSeconds)))) {
                    expired++;
                }
            } catch (BookingException | OptimisticLockingFailureException e) {
                // Locked or changed by a concurrent accept/cancel: the next run looks again if it is still searching.
                log.debug("No-driver timeout of ride {} skipped this run: {}", candidate.getId(), e.getMessage());
            } catch (RuntimeException e) {
                log.warn("No-driver timeout of ride {} failed; retried on the next run: {}", candidate.getId(),
                        e.getMessage());
            } finally {
                MDC.remove(TenantIdPropagation.MDC_KEY);
            }
        }
        return expired;
    }

    /** Moves the ride to NO_DRIVER when it is still searching; false when it moved on meanwhile. */
    private boolean expire(String rideId, int timeoutSeconds) {
        return rideLockService.withLock(rideId, () -> {
            RideRequestEntity ride = rideService.getRide(rideId);
            if (ride.getStatus() != RideStatus.SEARCHING) {
                return false;
            }
            RideStatus from = ride.getStatus();
            RideStatus to = stateMachine.transition(from, NoDriverTimeoutConstants.LIFECYCLE_EVENT);
            ride.setStatus(to);
            RideRequestEntity saved = rideRequestRepository.save(ride);
            lifecycleLogger.log(rideId, NoDriverTimeoutConstants.LIFECYCLE_EVENT, from, to, TripConstants.ACTOR_SYSTEM,
                    TripConstants.ACTOR_SYSTEM, Map.of(NoDriverTimeoutConstants.METADATA_TIMEOUT_SECONDS, timeoutSeconds));
            eventPublisher.publish(rideId, RideNotificationConstants.FRAME_NO_DRIVER, to.name(),
                    NoDriverTimeoutConstants.FRAME_MESSAGE, null);
            rideService.notifyRide(saved, RideNotificationConstants.EVENT_NO_DRIVER_FOUND,
                    Map.of(RideNotificationConstants.VAR_SEARCH_TIMEOUT_SECONDS, String.valueOf(timeoutSeconds)),
                    RideNotificationConstants.CHANNELS_PUSH_IN_APP);
            log.info("Ride {} ended as NO_DRIVER: nobody accepted within {} s", rideId, timeoutSeconds);
            return true;
        });
    }

    /** When the search started; rides from before the column was stored count from their creation. */
    private static LocalDateTime searchStartedAt(RideRequestEntity ride) {
        return ride.getSearchStartedAt() != null ? ride.getSearchStartedAt() : ride.getCreatedAt();
    }
}
