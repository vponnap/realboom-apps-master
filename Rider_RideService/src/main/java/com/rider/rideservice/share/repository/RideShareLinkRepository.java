package com.rider.rideservice.share.repository;

import com.rider.rideservice.share.entity.RideShareLinkEntity;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Persistence port for {@code ride_share_links}. */
public interface RideShareLinkRepository {

    RideShareLinkEntity save(RideShareLinkEntity link);

    /**
     * The link with this token hash, whatever its organization: the public read has no caller, and takes the
     * organization from the row it finds.
     */
    Optional<RideShareLinkEntity> findByTokenHash(String tokenHash);

    /** Not revoked, not ended and not expired at {@code now} links of the ride, oldest first, in the caller's organization. */
    List<RideShareLinkEntity> findActiveForRide(String rideId, Instant now);

    /** Revokes every not-yet-revoked link of the ride. @return how many were revoked */
    int revokeAllForRide(String rideId, Instant revokedAt);

    /** True when the ride has a link not yet marked ended (cheap check before {@link #markEnded}). */
    boolean existsNotEndedForRide(String rideId);

    /**
     * Marks the ride's not-yet-ended links as ended at {@code endedAt} and caps their expiry at {@code expiresAtCap}
     * (an earlier expiry is kept). @return how many links were updated
     */
    int markEnded(String rideId, Instant endedAt, Instant expiresAtCap);
}
