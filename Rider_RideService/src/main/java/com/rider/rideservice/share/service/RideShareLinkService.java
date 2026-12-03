package com.rider.rideservice.share.service;

import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.TenantIdPropagation;
import com.rider.rideservice.client.LocationServiceClient;
import com.rider.rideservice.config.RideSettings;
import com.rider.rideservice.config.ShareLinkProperties;
import com.rider.rideservice.config.ShareLinkSettings;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.location.dto.RideLastLocation;
import com.rider.rideservice.location.service.RideLastLocationStore;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.service.RideLifecycleLogger;
import com.rider.rideservice.service.RideService;
import com.rider.rideservice.share.ShareLinkConstants;
import com.rider.rideservice.share.dto.PublicTrackResponse;
import com.rider.rideservice.share.dto.ShareDriverInfo;
import com.rider.rideservice.share.dto.ShareLinkResponse;
import com.rider.rideservice.share.entity.RideShareLinkEntity;
import com.rider.rideservice.share.repository.RideShareLinkRepository;
import com.rider.rideservice.shared.exception.RideErrorCodes;
import com.rider.rideservice.shared.exception.RideRuleException;
import com.rider.rideservice.trip.RideParticipants;
import com.rider.rideservice.trip.TripConstants;
import com.rider.rideservice.trip.TripLocationRules;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Live trip sharing (contract section 7.4). The rider creates a link (a random token shown once; only its SHA-256 hash
 * is stored) and anyone holding it can read the trip's live position, driver first name/photo and vehicle through the
 * public endpoint, until the rider stops sharing, the ride ends (then {@code ENDED} for
 * {@code ride.share.endedGraceMinutes}) or {@code ride.share.maxHours} pass.
 * <p>
 * Because the token is never stored it cannot be shown again: a second "share" while a link is active issues another
 * token on the same expiry, the earlier link keeps working, and "stop sharing" revokes them all.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RideShareLinkService {

    private final RideService rideService;
    private final RideRequestRepository rideRequestRepository;
    private final RideShareLinkRepository linkRepository;
    private final RideSettings settings;
    private final RideLifecycleLogger lifecycleLogger;
    private final RideLastLocationStore lastLocationStore;
    private final LocationServiceClient locationServiceClient;
    private final ShareDriverCache driverCache;
    private final Clock clock;
    private final ShareLinkProperties shareProperties;

    /**
     * Issues a share link for the caller's own ride. The link's base is the admin setting {@code ride.share.baseUrl}
     * for the ride's city and organization, else the deployment's {@code rider.share.default-base-url}.
     *
     * @throws RideRuleException 403 not the ride's rider, 503 {@code RIDE_SHARE_NOT_CONFIGURED} (neither base is set),
     *         409 {@code RIDE_INVALID_STATE} unless the ride is between driver assignment and the end of the trip
     */
    @Transactional
    public ShareLinkResponse create(String rideId, AuthPrincipal principal) {
        RideRequestEntity ride = rideService.getRide(rideId);
        RideParticipants.requireRideCustomer(ride, principal);
        ShareLinkSettings share = settings.shareLinks(ride.getCityCode(), ride.getTenantId())
                .withFallbackBaseUrl(shareProperties.defaultBaseUrl());
        if (!share.enabled()) {
            throw new RideRuleException(HttpStatus.SERVICE_UNAVAILABLE, RideErrorCodes.RIDE_SHARE_NOT_CONFIGURED,
                    "Trip sharing is not available yet.");
        }
        if (!ShareLinkConstants.TRACKABLE_STATUSES.contains(ride.getStatus())) {
            throw RideRuleException.invalidState("A trip can be shared once a driver is assigned and until it ends (the ride is "
                    + ride.getStatus() + ").");
        }
        Instant now = clock.instant();
        List<RideShareLinkEntity> active = linkRepository.findActiveForRide(rideId, now);
        Instant expiresAt = active.stream().map(RideShareLinkEntity::getExpiresAt).min(Comparator.naturalOrder())
                .orElse(now.plus(Duration.ofHours(Math.max(1, share.maxHours()))));
        if (active.size() >= ShareLinkConstants.MAX_ACTIVE_LINKS_PER_RIDE) {
            RideShareLinkEntity oldest = active.get(0);
            oldest.setRevokedAt(now);
            linkRepository.save(oldest);
        }
        String token = ShareTokens.newToken();
        RideShareLinkEntity link = linkRepository.save(RideShareLinkEntity.builder()
                .id(UUID.randomUUID().toString())
                .tenantId(ride.getTenantId())
                .rideId(rideId)
                .customerId(ride.getCustomerId())
                .tokenHash(ShareTokens.hash(token))
                .createdAt(now)
                .expiresAt(expiresAt)
                .build());
        Map<String, Object> audit = new LinkedHashMap<>();
        audit.put(ShareLinkConstants.META_LINK_ID, link.getId());
        audit.put(ShareLinkConstants.META_EXPIRES_AT, expiresAt.toString());
        audit.put(ShareLinkConstants.META_RIDE_STATUS, ride.getStatus().name());
        // No status change: from/to stay null so the lifecycle consumers (driver release, caches) ignore the row.
        lifecycleLogger.log(rideId, ShareLinkConstants.AUDIT_LINK_CREATED, null, null, ride.getCustomerId(),
                TripConstants.ACTOR_ROLE_CUSTOMER, audit, ride.getDriverId());
        return new ShareLinkResponse(trimTrailingSlash(share.baseUrl()) + ShareLinkConstants.TRACK_FRAGMENT + token,
                expiresAt);
    }

    /** Stops sharing the caller's own ride: every link of it stops working. Idempotent. */
    @Transactional
    public void revoke(String rideId, AuthPrincipal principal) {
        RideRequestEntity ride = rideService.getRide(rideId);
        RideParticipants.requireRideCustomer(ride, principal);
        int revoked = linkRepository.revokeAllForRide(rideId, clock.instant());
        if (revoked > 0) {
            lifecycleLogger.log(rideId, ShareLinkConstants.AUDIT_LINK_REVOKED, null, null, ride.getCustomerId(),
                    TripConstants.ACTOR_ROLE_CUSTOMER, Map.of(ShareLinkConstants.META_REVOKED_COUNT, revoked,
                            ShareLinkConstants.META_RIDE_STATUS, ride.getStatus().name()), ride.getDriverId());
        }
    }

    /**
     * The public read. Empty (the controller answers a bare 404) for a missing, unknown, revoked or expired token, and
     * for a ride that no longer exists in the link's organization; {@code ENDED} for an ended ride within the grace.
     * <p>
     * The token is the only credential: the ride is looked up by the link's ride id without the caller's organization
     * scope (a viewer signed in to another organization reads the same answer as an anonymous one), and is answered
     * only when it belongs to the link's organization.
     */
    public Optional<PublicTrackResponse> track(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        Optional<RideShareLinkEntity> found = linkRepository.findByTokenHash(ShareTokens.hash(token.trim()))
                .filter(link -> link.usableAt(now));
        if (found.isEmpty()) {
            return Optional.empty();
        }
        RideShareLinkEntity link = found.get();
        // The read has no caller: the organization is the link's, for the ride lookup and every downstream call.
        String previousTenant = MDC.get(TenantIdPropagation.MDC_KEY);
        if (link.getTenantId() != null) {
            MDC.put(TenantIdPropagation.MDC_KEY, link.getTenantId());
        }
        try {
            return rideRequestRepository.findByIdIgnoringTenant(link.getRideId())
                    .filter(ride -> Objects.equals(ride.getTenantId(), link.getTenantId()))
                    .flatMap(ride -> answer(link, ride, now));
        } finally {
            if (previousTenant != null) {
                MDC.put(TenantIdPropagation.MDC_KEY, previousTenant);
            } else {
                MDC.remove(TenantIdPropagation.MDC_KEY);
            }
        }
    }

    /**
     * Marks the ride's links as ended now and caps their expiry at now + the city's grace. Called when the ride leaves
     * the trackable statuses ({@link ShareLinkEndListener}) and, as a fallback, by a read that finds it ended.
     *
     * @return the expiry cap applied
     */
    public Instant markRideEnded(RideRequestEntity ride, Instant endedAt) {
        int grace = Math.max(0, settings.shareLinks(ride.getCityCode(), ride.getTenantId()).endedGraceMinutes());
        Instant cap = endedAt.plus(Duration.ofMinutes(grace));
        linkRepository.markEnded(ride.getId(), endedAt, cap);
        return cap;
    }

    private Optional<PublicTrackResponse> answer(RideShareLinkEntity link, RideRequestEntity ride, Instant now) {
        if (ShareLinkConstants.ENDED_STATUSES.contains(ride.getStatus())) {
            return ended(link, ride, now);
        }
        if (!ShareLinkConstants.TRACKABLE_STATUSES.contains(ride.getStatus())) {
            // Between drivers (back to SEARCHING): the link stays live, with no driver or car to show until reassigned.
            return Optional.of(new PublicTrackResponse(ride.getStatus().name(), null, null, null, null,
                    ride.getVehicleType(), null, null, null, null,
                    new PublicTrackResponse.TrackPoint(ride.getPickupLat(), ride.getPickupLng(), ride.getPickupAddress()),
                    new PublicTrackResponse.TrackPoint(ride.getDropLat(), ride.getDropLng(), ride.getDropAddress()),
                    null));
        }
        Optional<RideLastLocation> position = currentPosition(ride);
        ShareDriverInfo driver = driverCache.find(ride.getDriverId(), ride.getTenantId()).orElse(null);
        boolean beforePickup = ShareLinkConstants.BEFORE_PICKUP_STATUSES.contains(ride.getStatus());
        Integer eta = position.map(p -> etaMinutes(p, beforePickup ? ride.getPickupLat() : ride.getDropLat(),
                beforePickup ? ride.getPickupLng() : ride.getDropLng())).orElse(null);
        return Optional.of(new PublicTrackResponse(
                ride.getStatus().name(),
                driver != null ? driver.firstName() : null,
                driver != null ? driver.photoUrl() : null,
                driver != null ? driver.vehicleModel() : null,
                driver != null ? driver.vehicleNumber() : null,
                driver != null && driver.vehicleType() != null ? driver.vehicleType()
                        : ride.getVehicleType(),
                position.map(RideLastLocation::lat).orElse(null),
                position.map(RideLastLocation::lng).orElse(null),
                position.map(RideLastLocation::heading).orElse(null),
                position.map(RideLastLocation::timestampMs).map(Instant::ofEpochMilli).orElse(null),
                new PublicTrackResponse.TrackPoint(ride.getPickupLat(), ride.getPickupLng(), ride.getPickupAddress()),
                new PublicTrackResponse.TrackPoint(ride.getDropLat(), ride.getDropLng(), ride.getDropAddress()),
                eta));
    }

    /**
     * {@code ENDED} for an ended ride, marking its links ended on the first read that sees it (when the end listener has
     * not yet). A concurrent read or the listener marking them at the same moment is no error: the ride is ended either
     * way. Empty once the grace has passed.
     */
    private Optional<PublicTrackResponse> ended(RideShareLinkEntity link, RideRequestEntity ride, Instant now) {
        if (link.getEndedAt() == null) {
            try {
                Instant cap = markRideEnded(ride, now);
                if (!now.isBefore(cap)) {
                    return Optional.empty();
                }
            } catch (OptimisticLockingFailureException e) {
                log.debug("Share links of ride {} were ended concurrently", ride.getId());
            }
        }
        return Optional.of(PublicTrackResponse.ended(ShareLinkConstants.STATUS_ENDED));
    }

    /**
     * The relay's cached last position of the ride's current driver, else Location's latest ping of that driver; none
     * when both are unknown. A cached position of an earlier driver of the ride (before a reassignment) is ignored.
     */
    private Optional<RideLastLocation> currentPosition(RideRequestEntity ride) {
        Optional<RideLastLocation> cached = lastLocationStore.find(ride.getId(), ride.getDriverId());
        if (cached.isPresent() || ride.getDriverId() == null) {
            return cached;
        }
        try {
            return locationServiceClient.getDriverPosition(ride.getDriverId(), ride.getTenantId())
                    .map(p -> new RideLastLocation(p.lat(), p.lng(), null, p.timestampMs(), ride.getDriverId()));
        } catch (DownstreamUnavailableException e) {
            log.warn("Location unavailable ({}) for the tracking page of ride {}", e.reason(), ride.getId());
            return Optional.empty();
        }
    }

    private static Integer etaMinutes(RideLastLocation position, Double targetLat, Double targetLng) {
        Integer meters = TripLocationRules.distanceMeters(position.lat(), position.lng(), targetLat, targetLng);
        if (meters == null) {
            return null;
        }
        double hours = (meters / 1000.0) / ShareLinkConstants.ETA_AVERAGE_SPEED_KMH;
        return (int) Math.ceil(hours * 60);
    }

    private static String trimTrailingSlash(String baseUrl) {
        String trimmed = baseUrl.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }
}
