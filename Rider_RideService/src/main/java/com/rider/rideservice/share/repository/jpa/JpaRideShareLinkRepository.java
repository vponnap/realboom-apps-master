package com.rider.rideservice.share.repository.jpa;

import com.rider.rideservice.share.entity.RideShareLinkEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Spring Data JPA access to {@code ride_share_links}; used only through {@link RideShareLinkRepositoryImpl}. */
interface JpaRideShareLinkRepository extends JpaRepository<RideShareLinkEntity, String> {

    Optional<RideShareLinkEntity> findByTokenHash(String tokenHash);

    @Query("select l from RideShareLinkEntity l where l.rideId = :rideId and l.revokedAt is null "
            + "and l.endedAt is null and l.expiresAt > :now order by l.createdAt asc, l.id asc")
    List<RideShareLinkEntity> findActiveForRide(@Param("rideId") String rideId, @Param("now") Instant now);

    /** A ride's links still open for revocation (a handful at most: one per "share" tap, capped while active). */
    List<RideShareLinkEntity> findByRideIdAndRevokedAtIsNull(String rideId);

    /** A ride's links not yet marked ended. */
    List<RideShareLinkEntity> findByRideIdAndEndedAtIsNull(String rideId);

    boolean existsByRideIdAndEndedAtIsNull(String rideId);
}
