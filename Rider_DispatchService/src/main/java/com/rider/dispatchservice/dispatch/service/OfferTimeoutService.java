package com.rider.dispatchservice.dispatch.service;

import com.rider.dispatchservice.dispatch.model.DispatchSearchEntity;
import com.rider.dispatchservice.dispatch.repository.DispatchSearchRepository;
import com.rider.dispatchservice.driver.model.DriverRideRequestEventEntity;
import com.rider.dispatchservice.driver.model.DriverStatus;
import com.rider.dispatchservice.driver.model.RideRequestEventType;
import com.rider.dispatchservice.driver.repository.DriverRepository;
import com.rider.dispatchservice.driver.repository.DriverRideRequestEventRepository;
import com.rider.dispatchservice.driver.service.DriverCacheService;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Adapted from the monolith's booking.service.PendingRideDispatchService redispatch scan.
 * Each cycle (under a lease lock, so only one instance runs it) it (1) reverts drivers who never
 * answered an offer back to AVAILABLE, records the outcome (EMA penalty + EXPIRED event) and tells the driver app
 * ({@code offer_expired}) so the offer closes there, then
 * (2) asks {@link DispatchService} to run the next round for every active search whose offers are
 * all closed, which is what makes the search continue after a batch times out.
 */
@Service
@Slf4j
public class OfferTimeoutService {

    private final DriverRideRequestEventRepository eventRepository;
    private final DriverRepository driverRepository;
    private final DriverCacheService driverCacheService;
    private final DriverAcceptanceRateService acceptanceRateService;
    private final DispatchSettings dispatchSettings;
    private final DispatchService dispatchService;
    private final DispatchSearchRepository searchRepository;
    private final DriverOfferPublisher offerPublisher;
    private final Clock clock;
    private final TransactionTemplate transaction;

    /**
     * Creates the sweeper; the transaction template wraps the expiry pass in one transaction.
     *
     * @param offerPublisher tells each driver whose offer expired, so the app closes it (sent after commit)
     */
    public OfferTimeoutService(DriverRideRequestEventRepository eventRepository,
                               DriverRepository driverRepository,
                               DriverCacheService driverCacheService,
                               DriverAcceptanceRateService acceptanceRateService,
                               DispatchSettings dispatchSettings,
                               DispatchService dispatchService,
                               DispatchSearchRepository searchRepository,
                               DriverOfferPublisher offerPublisher,
                               Clock clock,
                               PlatformTransactionManager transactionManager) {
        this.eventRepository = eventRepository;
        this.driverRepository = driverRepository;
        this.driverCacheService = driverCacheService;
        this.acceptanceRateService = acceptanceRateService;
        this.dispatchSettings = dispatchSettings;
        this.dispatchService = dispatchService;
        this.searchRepository = searchRepository;
        this.offerPublisher = offerPublisher;
        this.clock = clock;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    /** Scheduled entry point: expire stale offers, then advance searches that have no open offers. */
    @Scheduled(fixedRateString = "${rider.dispatch.offer-sweep-interval-ms:10000}",
            initialDelayString = "${rider.dispatch.offer-sweep-initial-delay-ms:0}")
    @SchedulerLock(name = DispatchConstants.OFFER_TIMEOUT_LOCK_NAME, lockAtMostFor = "PT2M", lockAtLeastFor = "PT2S")
    public void sweep() {
        expireStaleOffers();
        advanceIdleSearches();
    }

    /**
     * Expires every unanswered offer older than the offer TTL and younger than the sweep window. Runs in a single
     * transaction. An offer older than the window is no longer seen, so the window must outlast any sweeper downtime.
     */
    public void expireStaleOffers() {
        transaction.executeWithoutResult(status -> doExpireStaleOffers());
    }

    private void doExpireStaleOffers() {
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime cutoff = now.minusSeconds(dispatchSettings.offerTtlSeconds());
        LocalDateTime since = now.minusMinutes(dispatchSettings.offerSweepWindowMinutes());
        List<DriverRideRequestEventEntity> staleOffers = eventRepository.findUnansweredOffers(since, cutoff);

        for (DriverRideRequestEventEntity offer : staleOffers) {
            // Lock the driver row via the conditional update before deciding: a concurrent accept
            // holds it, and after it commits the re-check below sees ACCEPTED and skips the expiry.
            boolean reverted = driverRepository.transitionStatus(
                    offer.getDriverId(), DriverStatus.OFFERED, DriverStatus.AVAILABLE, now) == 1;
            if (reverted) {
                driverRepository.findById(offer.getDriverId()).ifPresent(driverCacheService::put);
            }
            if (!reverted && isAnswered(offer)) {
                continue;
            }
            acceptanceRateService.recordOutcome(offer.getDriverId(), false);
            eventRepository.save(DriverRideRequestEventEntity.builder()
                    .id(UUID.randomUUID().toString())
                    .rideId(offer.getRideId())
                    .driverId(offer.getDriverId())
                    .eventType(RideRequestEventType.EXPIRED)
                    .tenantId(offer.getTenantId())
                    .createdAt(now)
                    .build());
            // Live frame so the driver app closes the offer even if its own countdown drifted (sent after commit).
            offerPublisher.offerExpired(offer.getRideId(), offer.getDriverId());
            log.info("Offer for ride {} to driver {} expired unanswered", offer.getRideId(), offer.getDriverId());
        }
    }

    private boolean isAnswered(DriverRideRequestEventEntity offer) {
        return eventRepository
                .findByRideIdAndDriverIdOrderByCreatedAtDesc(offer.getRideId(), offer.getDriverId())
                .stream()
                .anyMatch(e -> e.getEventType() == RideRequestEventType.ACCEPTED
                        || e.getEventType() == RideRequestEventType.DECLINED
                        || e.getEventType() == RideRequestEventType.EXPIRED
                        || e.getEventType() == RideRequestEventType.WITHDRAWN);
    }

    /** Runs the next dispatch round for each search that is due; one failing ride never blocks the rest. */
    public void advanceIdleSearches() {
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime offerCutoff = now.minusSeconds(dispatchSettings.offerTtlSeconds());
        for (DispatchSearchEntity search : searchRepository.findDueForNextRound(now, offerCutoff)) {
            try {
                dispatchService.continueSearch(search.getRideId());
            } catch (RuntimeException e) {
                log.warn("Could not advance dispatch search for ride {}: {}", search.getRideId(), e.getMessage());
            }
        }
    }
}
