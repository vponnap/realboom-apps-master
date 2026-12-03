package com.rider.dispatchservice.dispatch.service;

import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.dispatchservice.client.LocationServiceClient;
import com.rider.dispatchservice.client.NmsServiceClient;
import com.rider.dispatchservice.client.RideServiceClient;
import com.rider.dispatchservice.client.dto.NearbyDriverLocation;
import com.rider.dispatchservice.client.dto.NotificationRequest;
import com.rider.dispatchservice.client.dto.RideDetails;
import com.rider.dispatchservice.dispatch.dto.NearbyDriverCandidate;
import com.rider.dispatchservice.dispatch.dto.OfferBatchResponse;
import com.rider.dispatchservice.dispatch.dto.SearchDispatchRequest;
import com.rider.dispatchservice.dispatch.model.DispatchSearchEntity;
import com.rider.dispatchservice.dispatch.model.DispatchSearchStatus;
import com.rider.dispatchservice.dispatch.repository.DispatchSearchRepository;
import com.rider.dispatchservice.driver.model.DriverEntity;
import com.rider.dispatchservice.driver.model.DriverRideRequestEventEntity;
import com.rider.dispatchservice.driver.model.DriverStatus;
import com.rider.dispatchservice.driver.model.RideRequestEventType;
import com.rider.dispatchservice.driver.repository.DriverRepository;
import com.rider.dispatchservice.driver.repository.DriverRideRequestEventRepository;
import com.rider.dispatchservice.driver.service.DriverCacheService;
import com.rider.dispatchservice.security.TenantAccess;
import com.rider.dispatchservice.shared.exception.BookingException;
import com.rider.dispatchservice.shared.exception.ConflictException;
import com.rider.dispatchservice.shared.exception.NotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The core ride-matching/offer engine for this service, adapted from the monolith's
 * booking.service.RideDispatchService, trimmed to this service's narrower ownership:
 *
 *  - Driver eligibility/ranking still lives here (batch-size, acceptance-rate-influenced
 *    ranking, same math as RideDispatchService.byDispatchScore()).
 *  - Spatial "who is nearby" search is delegated to LocationServiceClient (this service
 *    owns no GPS coordinates).
 *  - Ride existence/state and the eventual driver-assignment write are delegated to
 *    RideServiceClient (this service owns no ride_requests row).
 *  - The search is multi-round: each round offers the best drivers not yet offered this ride,
 *    widening the radius, until a driver accepts or the round/deadline limits are reached.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DispatchService {

    private final LocationServiceClient locationServiceClient;
    private final RideServiceClient rideServiceClient;
    private final NmsServiceClient nmsServiceClient;
    private final DriverRepository driverRepository;
    private final DriverCacheService driverCacheService;
    private final DriverRideRequestEventRepository eventRepository;
    private final DriverAcceptanceRateService acceptanceRateService;
    private final DispatchSettings dispatchSettings;
    private final DispatchRanker dispatchRanker;
    private final DispatchSearchRepository searchRepository;
    private final Clock clock;
    private final DriverOfferPublisher offerPublisher;
    private final TransactionTemplate transaction;
    private final RideCityResolver rideCityResolver;
    private final AirportQueueOrdering airportQueueOrdering;

    /**
     * What one round looks for, read once per round: the search's pickup, vehicle type, city and organization, and
     * the city's candidate filters.
     *
     * @param restrictToCityDrivers only drivers registered in {@code cityCode}
     * @param maxPickupEtaMinutes   longest estimated drive to the pickup; 0 or less for no limit
     * @param avgPickupSpeedKmph    speed used for that estimate
     */
    private record CandidateQuery(double pickupLat, double pickupLng, String vehicleType, String cityCode,
                                  String tenantId, boolean restrictToCityDrivers, int maxPickupEtaMinutes,
                                  double avgPickupSpeedKmph) {
    }

    /**
     * Starts (or resumes) the multi-round search for a ride and offers it to the next batch of
     * drivers. Idempotent: if the search already exists and still has open offers, those are
     * returned and nobody new is offered, so a redelivered ride-created event cannot double-offer.
     * Drivers already offered this ride (answered or not) are never offered it again.
     *
     * @param rideId  the ride to dispatch
     * @param request optional overrides for pickup point, vehicle type, a fixed radius and the ride's city (when it
     *                carries none, the city is found from the pickup point)
     * @return the drivers offered in this call (or the still-open ones on a repeat call)
     */
    @Transactional
    public OfferBatchResponse searchAndOffer(String rideId, SearchDispatchRequest request) {
        RideDetails ride = rideServiceClient.getRide(rideId);
        if (ride.getStatus() != null && !DispatchConstants.RIDE_STATUS_SEARCHING.equals(ride.getStatus())) {
            if (findSearch(rideId).isPresent()) {
                searchRepository.close(rideId, DispatchSearchStatus.CANCELLED, now());
                publishCancelledToUnansweredOffers(rideId, ride.getStatus());
            }
            return response(rideId, List.of(), findSearch(rideId)
                    .map(DispatchSearchEntity::getStatus).orElse(null));
        }

        Optional<DispatchSearchEntity> existing = findSearch(rideId);
        if (existing.isEmpty()) {
            double pickupLat = request.getPickupLat() != null ? request.getPickupLat() : ride.getPickupLat();
            double pickupLng = request.getPickupLng() != null ? request.getPickupLng() : ride.getPickupLng();
            String vehicleType = request.getVehicleType() != null ? request.getVehicleType() : ride.getVehicleType();
            String tenantId = searchTenant(request);
            String cityCode = rideCityResolver.resolve(request.getCityCode(), pickupLat, pickupLng, tenantId);
            int inserted;
            try {
                inserted = searchRepository.insertIfAbsent(rideId, DispatchSearchStatus.ACTIVE.name(),
                        request.getRadiusKm(), pickupLat, pickupLng,
                        vehicleType, null, now(), tenantId, cityCode);
            } catch (DataIntegrityViolationException e) {
                throw new ConflictException("Dispatch search for ride " + rideId + " is already being started");
            }
            existing = findSearch(rideId);
            if (existing.isEmpty()) {
                // A search exists but belongs to another organization: to this caller it does not exist.
                throw new NotFoundException("Dispatch search not found for ride " + rideId);
            }
            if (inserted == 0) {
                return currentState(existing.get());
            }
        } else if (existing.get().getStatus() != DispatchSearchStatus.ACTIVE) {
            return response(rideId, List.of(), existing.get().getStatus());
        } else {
            List<String> open = openOfferDriverIds(rideId);
            if (!open.isEmpty()) {
                return response(rideId, open, DispatchSearchStatus.ACTIVE);
            }
        }
        return runRound(existing.orElseThrow(), ride);
    }

    /**
     * Runs the next round of an active search once its previous offers are all closed. Called by
     * the offer-timeout sweeper and after a decline. No-op if the search is not active, still has
     * open offers, or is waiting out its retry delay.
     *
     * @param rideId the ride whose search should advance
     */
    @Transactional
    public void continueSearch(String rideId) {
        Optional<DispatchSearchEntity> found = findSearch(rideId);
        if (found.isEmpty() || found.get().getStatus() != DispatchSearchStatus.ACTIVE) {
            return;
        }
        DispatchSearchEntity search = found.get();
        LocalDateTime now = now();
        if (!openOfferDriverIds(rideId).isEmpty()
                || (search.getNextRoundAt() != null && search.getNextRoundAt().isAfter(now))) {
            return;
        }
        RideDetails ride;
        try {
            ride = rideServiceClient.getRide(rideId);
        } catch (NotFoundException e) {
            searchRepository.close(rideId, DispatchSearchStatus.CANCELLED, now);
            return;
        }
        if (ride.getStatus() != null && !DispatchConstants.RIDE_STATUS_SEARCHING.equals(ride.getStatus())) {
            searchRepository.close(rideId, DispatchSearchStatus.CANCELLED, now);
            publishCancelledToUnansweredOffers(rideId, ride.getStatus());
            return;
        }
        runRound(search, ride);
    }

    /** Tells drivers still holding an unanswered offer that the ride is gone (best-effort live push). */
    private void publishCancelledToUnansweredOffers(String rideId, String rideStatus) {
        for (String driverId : unansweredOfferDriverIds(rideId)) {
            offerPublisher.rideCancelled(rideId, driverId, rideStatus);
        }
    }

    private OfferBatchResponse currentState(DispatchSearchEntity search) {
        if (search.getStatus() != DispatchSearchStatus.ACTIVE) {
            return response(search.getRideId(), List.of(), search.getStatus());
        }
        return response(search.getRideId(), openOfferDriverIds(search.getRideId()), search.getStatus());
    }

    private OfferBatchResponse runRound(DispatchSearchEntity search, RideDetails ride) {
        String rideId = search.getRideId();
        String cityCode = search.getCityCode();
        String tenantId = search.getTenantId();
        LocalDateTime now = now();
        int maxRounds = dispatchSettings.maxRounds(cityCode, tenantId);
        boolean deadlinePassed = search.getStartedAt()
                .plusSeconds(dispatchSettings.searchDeadlineSeconds(cityCode, tenantId)).isBefore(now);
        if (deadlinePassed || search.getRoundNo() >= maxRounds) {
            return exhaust(rideId, now);
        }
        if (searchRepository.claimRound(rideId, search.getRoundNo(), now) == 0) {
            return currentState(findSearch(rideId).orElse(search));
        }

        double[] radii = dispatchSettings.searchRadiiKm(search.getVehicleType(), search.getRequestedRadiusKm(),
                cityCode, tenantId);
        CandidateQuery query = candidateQuery(search);
        int batchSize = dispatchSettings.effectiveBatchSize(cityCode, tenantId);
        Set<String> excluded = offeredDriverIds(rideId);
        List<String> batch = new ArrayList<>();
        int radiusIndex = Math.min(search.getRadiusIndex(), radii.length - 1);
        for (int i = radiusIndex; i < radii.length && batch.isEmpty(); i++) {
            radiusIndex = i;
            List<NearbyDriverCandidate> candidates;
            try {
                candidates = findEligibleCandidates(query, radii[i], excluded, batchSize);
            } catch (DownstreamUnavailableException e) {
                return deferRoundAfterOutage(search, radiusIndex, batch, e, now);
            }
            for (NearbyDriverCandidate candidate : candidates) {
                if (batch.size() >= batchSize) {
                    break;
                }
                if (tryOffer(rideId, ride, candidate, now)) {
                    batch.add(candidate.getDriverId());
                    excluded.add(candidate.getDriverId());
                }
            }
        }

        if (batch.isEmpty()) {
            boolean lastRound = search.getRoundNo() + 1 >= maxRounds;
            if (lastRound) {
                return exhaust(rideId, now);
            }
            searchRepository.recordProgress(rideId, radiusIndex,
                    now.plusSeconds(dispatchSettings.emptyRoundRetrySeconds(cityCode, tenantId)), now);
            log.info("No eligible drivers for ride {} in round {}", rideId, search.getRoundNo() + 1);
            return response(rideId, List.of(), DispatchSearchStatus.ACTIVE);
        }

        searchRepository.recordProgress(rideId, radiusIndex, null, now);
        log.info("Ride {} round {} offered to {} driver(s): {}", rideId, search.getRoundNo() + 1, batch.size(), batch);
        return response(rideId, batch, DispatchSearchStatus.ACTIVE);
    }

    /**
     * The Location service could not answer, so nobody knows whether drivers are nearby. This is not
     * "no drivers": the round is given back (the outage does not use up a round or widen the radius)
     * and the search stays ACTIVE with a short retry delay, so the sweeper tries again. Offers already
     * made earlier in this same round (a wider-radius step after a narrower one) are kept.
     */
    private OfferBatchResponse deferRoundAfterOutage(DispatchSearchEntity search, int radiusIndex,
                                                     List<String> offeredSoFar,
                                                     DownstreamUnavailableException e, LocalDateTime now) {
        String rideId = search.getRideId();
        log.warn("Dispatch round {} for ride {} deferred: {} unavailable ({}); search stays ACTIVE and will retry",
                search.getRoundNo() + 1, rideId, e.downstream(), e.reason());
        searchRepository.deferRound(rideId, search.getRoundNo() + 1, radiusIndex,
                now.plusSeconds(dispatchSettings.emptyRoundRetrySeconds(search.getCityCode(), search.getTenantId())),
                now);
        return response(rideId, offeredSoFar, DispatchSearchStatus.ACTIVE);
    }

    private OfferBatchResponse exhaust(String rideId, LocalDateTime now) {
        if (searchRepository.close(rideId, DispatchSearchStatus.EXHAUSTED, now) == 1) {
            log.info("Dispatch search for ride {} ended: no driver found", rideId);
        }
        return response(rideId, List.of(), DispatchSearchStatus.EXHAUSTED);
    }

    private OfferBatchResponse response(String rideId, List<String> offered, DispatchSearchStatus status) {
        return OfferBatchResponse.builder()
                .rideId(rideId)
                .offeredDriverIds(offered)
                .offerTtlSeconds(dispatchSettings.offerTtlSeconds())
                .searchStatus(status != null ? status.name() : null)
                .build();
    }

    /**
     * Accepts an offer for a driver. The ride and the driver are each claimed with a conditional
     * update, so two concurrent accepts for one ride, or one driver accepting two rides, cannot
     * both succeed. A repeat accept by the winning driver is a no-op.
     * <p>
     * The ride is read before the transaction opens, so that call holds no database connection. It was never protected
     * by the transaction either: the conditional updates and Ride's own checks decide the winner. The offer is checked
     * first so a repeat or refused accept answers as before without calling Ride, and again inside the transaction.
     *
     * @param rideId   the ride being accepted
     * @param driverId the accepting driver
     * @throws BookingException  if the driver was never offered the ride (HTTP 400)
     * @throws ConflictException if the offer is expired, withdrawn, or the ride is already assigned (HTTP 409)
     */
    public void acceptOffer(String rideId, String driverId) {
        // One instant for both checks and every write, as when this ran in a single transaction.
        LocalDateTime now = now();
        if (openOffer(rideId, driverId, now).isEmpty()) {
            return;
        }
        RideDetails ride = rideServiceClient.getRide(rideId);
        transaction.executeWithoutResult(status -> acceptInTransaction(rideId, driverId, ride, now));
    }

    /** @return the open offer, or empty when this driver already accepted; throws when it can no longer be accepted */
    private Optional<DriverRideRequestEventEntity> openOffer(String rideId, String driverId, LocalDateTime now) {
        List<DriverRideRequestEventEntity> pairEvents = eventRepository
                .findByRideIdAndDriverIdOrderByCreatedAtDesc(rideId, driverId);
        Optional<DriverRideRequestEventEntity> lastOffer = eventRepository
                .findFirstByRideIdAndDriverIdAndEventTypeOrderByCreatedAtDesc(rideId, driverId, RideRequestEventType.OFFERED);
        if (lastOffer.isEmpty()) {
            throw new BookingException("Driver " + driverId + " was not offered ride " + rideId);
        }
        RideRequestEventType latest = latestType(pairEvents);
        if (latest == RideRequestEventType.ACCEPTED) {
            log.info("Driver {} repeated accept for ride {}; already accepted", driverId, rideId);
            return Optional.empty();
        }
        boolean expired = lastOffer.get().getCreatedAt()
                .plusSeconds(dispatchSettings.offerTtlSeconds()).isBefore(now);
        if (latest != RideRequestEventType.OFFERED || expired) {
            throw new ConflictException("Offer for ride " + rideId + " is no longer open");
        }
        return lastOffer;
    }

    private void acceptInTransaction(String rideId, String driverId, RideDetails ride, LocalDateTime now) {
        Optional<DriverRideRequestEventEntity> offer = openOffer(rideId, driverId, now);
        if (offer.isEmpty()) {
            return;
        }
        // DRIVER_ASSIGNED to this same driver means an earlier attempt got as far as Ride's assign-driver
        // and failed before accept (the transaction rolled back here): resume it, Ride treats both calls as no-ops.
        boolean resumingOwnAssignment = DispatchConstants.RIDE_STATUS_DRIVER_ASSIGNED.equals(ride.getStatus())
                && driverId.equals(ride.getDriverId());
        if (ride.getStatus() != null && !DispatchConstants.RIDE_STATUS_SEARCHING.equals(ride.getStatus())
                && !resumingOwnAssignment) {
            throw new ConflictException("Ride " + rideId + " is already assigned or no longer searching");
        }

        claimRide(rideId, driverId, ride, now);
        if (driverRepository.transitionStatus(driverId, DriverStatus.OFFERED, DriverStatus.BUSY, now) == 0) {
            throw new ConflictException("Driver " + driverId + " no longer holds an open offer");
        }
        refreshCache(driverId);

        // The accepted driver's distance to the pickup, stored on the offer when it was made.
        rideServiceClient.assignDriver(rideId, driverId, offer.get().getDistanceKm());

        acceptanceRateService.recordOutcome(driverId, true);
        recordEvent(rideId, driverId, RideRequestEventType.ACCEPTED, null, now);
        withdrawOtherOffers(rideId, driverId, now);
        log.info("Driver {} accepted ride {}", driverId, rideId);
    }

    private void claimRide(String rideId, String driverId, RideDetails ride, LocalDateTime now) {
        if (searchRepository.claimForAssignment(rideId, driverId, now) == 1) {
            return;
        }
        if (searchRepository.existsById(rideId)) {
            throw new ConflictException("Ride " + rideId + " is already assigned or its search has ended");
        }
        // Offer made before multi-round search state existed: claim by inserting the row as ASSIGNED.
        int inserted;
        try {
            inserted = searchRepository.insertIfAbsent(rideId, DispatchSearchStatus.ASSIGNED.name(), null,
                    ride.getPickupLat(), ride.getPickupLng(),
                    ride.getVehicleType(), driverId, now,
                    TenantAccess.stamp(), null);
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("Ride " + rideId + " is already assigned");
        }
        if (inserted == 0) {
            throw new ConflictException("Ride " + rideId + " is already assigned");
        }
    }

    /**
     * A ride ended (cancelled, expired, no driver, completed) while drivers still hold an unanswered offer on it:
     * closes the search, withdraws those offers, frees the drivers at once instead of waiting for the offer timeout,
     * and tells them live that the ride is gone. A no-op when nothing is open.
     *
     * @param rideId     the ride that ended
     * @param rideStatus its final status, sent to the drivers as the reason
     */
    @Transactional
    public void closeOffersForEndedRide(String rideId, String rideStatus) {
        LocalDateTime now = now();
        searchRepository.close(rideId, DispatchSearchStatus.CANCELLED, now);
        for (String driverId : unansweredOfferDriverIds(rideId)) {
            recordEvent(rideId, driverId, RideRequestEventType.WITHDRAWN,
                    DispatchConstants.WITHDRAWN_REASON_RIDE_ENDED, now);
            if (driverRepository.transitionStatus(driverId, DriverStatus.OFFERED, DriverStatus.AVAILABLE, now) == 1) {
                refreshCache(driverId);
            }
            offerPublisher.rideCancelled(rideId, driverId, rideStatus);
            log.info("Offer for ride {} withdrawn from driver {}: ride reached {}", rideId, driverId, rideStatus);
        }
    }

    private void withdrawOtherOffers(String rideId, String winnerId, LocalDateTime now) {
        for (String driverId : unansweredOfferDriverIds(rideId)) {
            if (driverId.equals(winnerId)) {
                continue;
            }
            recordEvent(rideId, driverId, RideRequestEventType.WITHDRAWN,
                    DispatchConstants.WITHDRAWN_REASON_ACCEPTED_BY_OTHER, now);
            if (driverRepository.transitionStatus(driverId, DriverStatus.OFFERED, DriverStatus.AVAILABLE, now) == 1) {
                refreshCache(driverId);
            }
            notifyOfferWithdrawn(rideId, driverId);
            offerPublisher.rideTaken(rideId, driverId);
            log.info("Offer for ride {} withdrawn from driver {}", rideId, driverId);
        }
    }

    /**
     * Records a driver's decline and frees them. A decline for an offer that is no longer open
     * (expired, withdrawn, already answered) is ignored so it cannot skew the acceptance rate.
     * When the decline closes the last open offer, the next round starts immediately.
     *
     * @param rideId   the ride declined
     * @param driverId the declining driver
     * @param reason   optional free-text reason
     */
    @Transactional
    public void declineOffer(String rideId, String driverId, String reason) {
        RideRequestEventType latest = latestType(eventRepository
                .findByRideIdAndDriverIdOrderByCreatedAtDesc(rideId, driverId));
        if (latest != RideRequestEventType.OFFERED) {
            log.info("Ignoring decline from driver {} for ride {}: offer not open", driverId, rideId);
            return;
        }
        LocalDateTime now = now();
        if (driverRepository.transitionStatus(driverId, DriverStatus.OFFERED, DriverStatus.AVAILABLE, now) == 1) {
            refreshCache(driverId);
        }

        acceptanceRateService.recordOutcome(driverId, false);
        recordEvent(rideId, driverId, RideRequestEventType.DECLINED, reason, now);
        log.info("Driver {} declined ride {} (reason={})", driverId, rideId, reason);
        try {
            continueSearch(rideId);
        } catch (RuntimeException e) {
            log.warn("Could not start next dispatch round for ride {} after decline: {}", rideId, e.getMessage());
        }
    }

    /**
     * Notifies a driver they have a new ride offer (HLD "Driver Assigned"-equivalent from the
     * driver's own perspective, so the app surfaces it even if backgrounded/killed).
     *
     * NMS's NotificationEvent enum has DRIVER_OFFERED, but the existing offer flow and its templates
     * use DRIVER_ASSIGNED; that key is kept unchanged here. Recipient is addressed via
     * {@code userIds=[driverId]}: this service only has driverId on hand, not a phone/email.
     *
     * Non-fatal by design: NmsServiceClient.notify() already swallows its own failures; this
     * wrapper additionally guards so a notification never risks the offer batch that just ran.
     */
    private void notifyDriverOffered(String rideId, String driverId, java.time.Instant expiresAt, int ttlSeconds) {
        try {
            nmsServiceClient.notify(NotificationRequest.builder()
                    .event(DispatchConstants.OFFER_NOTIFICATION_EVENT)
                    // The offer window travels in the push data so the app counts down to the server's expiry.
                    .variables(Map.of("rideId", rideId,
                            DispatchConstants.OFFER_FIELD_TTL_SECONDS, String.valueOf(ttlSeconds),
                            DispatchConstants.OFFER_VARIABLE_EXPIRES_AT, expiresAt.toString()))
                    .userIds(List.of(driverId))
                    .sourceService(DispatchConstants.NMS_SOURCE_SERVICE)
                    .eventCode(DispatchConstants.OFFER_NOTIFICATION_EVENT)
                    .entityType(DispatchConstants.NMS_ENTITY_TYPE_RIDE)
                    .entityId(rideId)
                    .build());
        } catch (Exception e) {
            log.warn("Unexpected failure preparing NMS offer notification for ride {} driver {}: {}",
                    rideId, driverId, e.getMessage());
        }
    }

    private void notifyOfferWithdrawn(String rideId, String driverId) {
        String event = dispatchSettings.withdrawnNotificationEvent();
        if (event == null || event.isBlank()) {
            return;
        }
        try {
            nmsServiceClient.notify(NotificationRequest.builder()
                    .event(event)
                    .variables(Map.of("rideId", rideId))
                    .userIds(List.of(driverId))
                    .sourceService(DispatchConstants.NMS_SOURCE_SERVICE)
                    .eventCode(event)
                    .entityType(DispatchConstants.NMS_ENTITY_TYPE_RIDE)
                    .entityId(rideId)
                    .build());
        } catch (Exception e) {
            log.warn("Unexpected failure preparing NMS withdrawal notification for ride {} driver {}: {}",
                    rideId, driverId, e.getMessage());
        }
    }

    /**
     * Atomically moves the driver AVAILABLE to OFFERED and records the offer, with the driver's distance to the pickup
     * (sent to Ride when the driver accepts); false if someone else got them first.
     */
    private boolean tryOffer(String rideId, RideDetails ride, NearbyDriverCandidate candidate, LocalDateTime now) {
        String driverId = candidate.getDriverId();
        if (driverRepository.transitionStatus(driverId, DriverStatus.AVAILABLE, DriverStatus.OFFERED, now) == 0) {
            return false;
        }
        refreshCache(driverId);
        recordEvent(rideId, driverId, RideRequestEventType.OFFERED, null, now, candidate.getDistanceKm());
        int ttlSeconds = dispatchSettings.offerTtlSeconds();
        java.time.Instant expiresAt = offerExpiresAt(now, ttlSeconds);
        notifyDriverOffered(rideId, driverId, expiresAt, ttlSeconds);
        offerPublisher.rideOffered(rideId, ride, driverId, expiresAt, ttlSeconds);
        return true;
    }

    /** The instant an offer made at {@code offeredAt} (a time on this service's clock) closes. */
    private java.time.Instant offerExpiresAt(LocalDateTime offeredAt, int ttlSeconds) {
        return offeredAt.plusSeconds(ttlSeconds).atZone(clock.getZone()).toInstant();
    }

    private void refreshCache(String driverId) {
        driverRepository.findById(driverId).ifPresent(driverCacheService::put);
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    /** Drivers already offered this ride in any earlier round, whatever their answer. */
    private Set<String> offeredDriverIds(String rideId) {
        Set<String> ids = new HashSet<>();
        for (DriverRideRequestEventEntity e : eventRepository.findByRideIdOrderByCreatedAtAsc(rideId)) {
            if (e.getEventType() == RideRequestEventType.OFFERED) {
                ids.add(e.getDriverId());
            }
        }
        return ids;
    }

    /** Latest event per driver for this ride, in event order. */
    private Map<String, DriverRideRequestEventEntity> latestEventPerDriver(String rideId) {
        List<DriverRideRequestEventEntity> events = new ArrayList<>(eventRepository.findByRideIdOrderByCreatedAtAsc(rideId));
        events.sort(Comparator.comparing(DriverRideRequestEventEntity::getCreatedAt)
                .thenComparing(e -> e.getEventType() == RideRequestEventType.OFFERED ? 0 : 1));
        Map<String, DriverRideRequestEventEntity> latest = new LinkedHashMap<>();
        for (DriverRideRequestEventEntity e : events) {
            latest.put(e.getDriverId(), e);
        }
        return latest;
    }

    /** Drivers whose latest event for this ride is OFFERED (not yet answered, expired or withdrawn). */
    private List<String> unansweredOfferDriverIds(String rideId) {
        return latestEventPerDriver(rideId).values().stream()
                .filter(e -> e.getEventType() == RideRequestEventType.OFFERED)
                .map(DriverRideRequestEventEntity::getDriverId)
                .toList();
    }

    /** Unanswered offers that are still within their time-to-live. */
    private List<String> openOfferDriverIds(String rideId) {
        LocalDateTime cutoff = now().minusSeconds(dispatchSettings.offerTtlSeconds());
        return latestEventPerDriver(rideId).values().stream()
                .filter(e -> e.getEventType() == RideRequestEventType.OFFERED && !e.getCreatedAt().isBefore(cutoff))
                .map(DriverRideRequestEventEntity::getDriverId)
                .toList();
    }

    /** Latest event type from a list; same-instant ties favour the later lifecycle step. */
    private static RideRequestEventType latestType(List<DriverRideRequestEventEntity> events) {
        return events.stream()
                .max(Comparator.comparing(DriverRideRequestEventEntity::getCreatedAt)
                        .thenComparing(e -> e.getEventType() == RideRequestEventType.OFFERED ? 0 : 1))
                .map(DriverRideRequestEventEntity::getEventType)
                .orElse(null);
    }

    private void recordEvent(String rideId, String driverId, RideRequestEventType type, String reason, LocalDateTime at) {
        recordEvent(rideId, driverId, type, reason, at, null);
    }

    /** @param pickupDistanceKm the driver's distance to the pickup (OFFERED events), null otherwise */
    private void recordEvent(String rideId, String driverId, RideRequestEventType type, String reason, LocalDateTime at,
                             Double pickupDistanceKm) {
        eventRepository.save(DriverRideRequestEventEntity.builder()
                .id(UUID.randomUUID().toString())
                .rideId(rideId)
                .driverId(driverId)
                .eventType(type)
                .reason(reason)
                .distanceKm(pickupDistanceKm)
                .createdAt(at)
                .tenantId(eventTenant(rideId))
                .build());
    }

    /** The organization a ride dispatch records belong to: the caller's, else the one on the ride's search. */
    private String eventTenant(String rideId) {
        String stamped = TenantAccess.stamp();
        if (stamped != null) {
            return stamped;
        }
        return searchRepository.findById(rideId).map(DispatchSearchEntity::getTenantId).orElse(null);
    }

    /** Organization to store on a new search: the caller's, else the one the ride-created event carried, else none. */
    private static String searchTenant(SearchDispatchRequest request) {
        String stamped = TenantAccess.stamp();
        return stamped != null ? stamped : request.getTenantId();
    }

    /** The search for a ride, if it exists and the caller's organization may see it. */
    private Optional<DispatchSearchEntity> findSearch(String rideId) {
        return searchRepository.findById(rideId).filter(search -> TenantAccess.canSee(search.getTenantId()));
    }

    /** Reads the round's candidate filters for the search's city and organization. */
    private CandidateQuery candidateQuery(DispatchSearchEntity search) {
        String cityCode = search.getCityCode();
        String tenantId = search.getTenantId();
        boolean restrict = dispatchSettings.restrictToCityDrivers(cityCode, tenantId);
        int maxEta = dispatchSettings.maxPickupEtaMinutes(cityCode, tenantId);
        double speed = maxEta > 0 ? dispatchSettings.avgPickupSpeedKmph(cityCode, tenantId) : 0;
        if (maxEta > 0 && !(speed > 0)) {
            log.warn("Ignoring setting {}: setting {} is not positive", DispatchSettingKeys.MAX_PICKUP_ETA_MINUTES,
                    DispatchSettingKeys.AVG_PICKUP_SPEED_KMPH);
            maxEta = 0;
        }
        return new CandidateQuery(search.getPickupLat(), search.getPickupLng(), search.getVehicleType(), cityCode,
                tenantId, restrict, maxEta, speed);
    }

    /**
     * Finds AVAILABLE drivers near the pickup point, skipping {@code excluded} drivers (already
     * offered this ride): asks the Location service for spatial candidates, then filters/ranks
     * using this service's own cache of driver operational status + acceptance-rate history
     * (neither of which the Location service knows about). A driver of another organization than the ride is never
     * a candidate (a side with no organization is compatible with any).
     *
     * @param needed the batch size: fewer eligible drivers than this after a cut answer makes Location be asked again
     */
    private List<NearbyDriverCandidate> findEligibleCandidates(CandidateQuery query, double radiusKm,
                                                               Set<String> excluded, int needed) {
        int limit = dispatchSettings.candidateLimit();
        if (limit <= 0) {
            return eligibleCandidates(locationServiceClient.findNearbyDrivers(query.pickupLat(), query.pickupLng(),
                    radiusKm, query.vehicleType(), null), query, excluded);
        }
        // Location cuts the list before busy, already-offered and other-organization drivers are filtered out here. When
        // the cut was reached and too few drivers are left to fill a batch, ask again for more: a dense area of busy
        // drivers must not hide free ones just beyond them. With normal supply the first answer is used as it is.
        int ask = limit + excluded.size();
        for (int round = 1; ; round++) {
            List<NearbyDriverLocation> nearby = locationServiceClient.findNearbyDrivers(query.pickupLat(),
                    query.pickupLng(), radiusKm, query.vehicleType(), ask);
            List<NearbyDriverCandidate> candidates = eligibleCandidates(nearby, query, excluded);
            boolean cut = nearby.size() >= ask;
            if (!cut || candidates.size() >= needed || round >= DispatchConstants.CANDIDATE_LIMIT_MAX_ASKS) {
                return candidates;
            }
            ask = Math.multiplyExact(ask, DispatchConstants.CANDIDATE_LIMIT_GROWTH_FACTOR);
        }
    }

    /**
     * Nearby drivers not yet offered the ride, available, of a compatible organization and passing the city's filters
     * (city drivers only, pickup ETA), best first; queue-zone drivers first when the airport queue applies.
     */
    private List<NearbyDriverCandidate> eligibleCandidates(List<NearbyDriverLocation> nearby, CandidateQuery query,
                                                          Set<String> excluded) {
        List<NearbyDriverLocation> notOffered = nearby.stream().filter(loc -> !excluded.contains(loc.getDriverId())).toList();
        Set<String> available = driverCacheService.findAvailable(
                notOffered.stream().map(NearbyDriverLocation::getDriverId).toList());
        List<NearbyDriverLocation> eligible = notOffered.stream().filter(loc -> available.contains(loc.getDriverId())).toList();
        Map<String, DriverEntity> drivers = driverCacheService.findAllById(
                eligible.stream().map(NearbyDriverLocation::getDriverId).toList());

        List<NearbyDriverCandidate> ranked = dispatchRanker.rank(eligible.stream()
                .filter(loc -> TenantAccess.compatible(query.tenantId(), tenantOf(drivers.get(loc.getDriverId()))))
                .filter(loc -> inRideCity(drivers.get(loc.getDriverId()), query))
                .map(loc -> toCandidate(loc, drivers.get(loc.getDriverId()), query.pickupLat(), query.pickupLng()))
                .filter(candidate -> withinPickupEta(candidate, query))
                .toList(), query.cityCode(), query.tenantId());
        return airportQueueOrdering.order(ranked, drivers, query.pickupLat(), query.pickupLng(), query.cityCode(),
                query.tenantId());
    }

    /**
     * {@code dispatch.restrictToCityDrivers}: the driver's city must equal the ride's city code (ignoring case and
     * surrounding spaces); while it is on, drivers without a city, or a ride without a city, find no match.
     */
    private static boolean inRideCity(DriverEntity driver, CandidateQuery query) {
        if (!query.restrictToCityDrivers()) {
            return true;
        }
        String driverCity = driver == null ? null : driver.getCity();
        return driverCity != null && query.cityCode() != null && driverCity.trim().equalsIgnoreCase(query.cityCode());
    }

    /** {@code dispatch.maxPickupEtaMinutes}: estimated drive = distance / average speed. */
    private static boolean withinPickupEta(NearbyDriverCandidate candidate, CandidateQuery query) {
        if (query.maxPickupEtaMinutes() <= 0) {
            return true;
        }
        double etaMinutes = candidate.getDistanceKm() * DispatchConstants.MINUTES_PER_HOUR / query.avgPickupSpeedKmph();
        return etaMinutes <= query.maxPickupEtaMinutes();
    }

    private static String tenantOf(DriverEntity driver) {
        return driver == null ? null : driver.getTenantId();
    }

    private NearbyDriverCandidate toCandidate(NearbyDriverLocation loc, DriverEntity driver, double pickupLat, double pickupLng) {
        double distance = loc.getDistanceKm() > 0
                ? loc.getDistanceKm()
                : haversineDistance(pickupLat, pickupLng, loc.getLatitude(), loc.getLongitude());
        String driverName = driver == null ? null : driver.getName();
        return NearbyDriverCandidate.builder()
                .driverId(loc.getDriverId())
                .driverName(driverName)
                .latitude(loc.getLatitude())
                .longitude(loc.getLongitude())
                .distanceKm(Math.round(distance * DispatchConstants.DISTANCE_ROUNDING_FACTOR)
                        / DispatchConstants.DISTANCE_ROUNDING_FACTOR)
                .build();
    }

    private double haversineDistance(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return DispatchConstants.EARTH_RADIUS_KM * c;
    }
}
