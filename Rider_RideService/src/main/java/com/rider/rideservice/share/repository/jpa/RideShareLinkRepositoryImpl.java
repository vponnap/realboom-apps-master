package com.rider.rideservice.share.repository.jpa;

import com.rider.rideservice.security.TenantAccess;
import com.rider.rideservice.share.entity.RideShareLinkEntity;
import com.rider.rideservice.share.repository.RideShareLinkRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * JPA/Postgres adapter for {@link RideShareLinkRepository}. Reads for a caller are limited to the caller's organization
 * ({@link TenantAccess}); the token lookup is not, because the public read has no caller and the row names the
 * organization. Writes are by ride id, after the caller's access to that ride was checked.
 */
@Repository
@RequiredArgsConstructor
class RideShareLinkRepositoryImpl implements RideShareLinkRepository {

    private final JpaRideShareLinkRepository jpaRepository;

    @Override
    public RideShareLinkEntity save(RideShareLinkEntity link) {
        return jpaRepository.save(link);
    }

    @Override
    public Optional<RideShareLinkEntity> findByTokenHash(String tokenHash) {
        return jpaRepository.findByTokenHash(tokenHash);
    }

    @Override
    public List<RideShareLinkEntity> findActiveForRide(String rideId, Instant now) {
        return jpaRepository.findActiveForRide(rideId, now).stream()
                .filter(link -> TenantAccess.canSee(link.getTenantId()))
                .toList();
    }

    /**
     * Entity updates rather than a bulk JPQL update: a ride has only a few links, and this keeps the instants bound
     * exactly as on insert (and the optimistic-lock version honoured).
     */
    @Override
    @Transactional
    public int revokeAllForRide(String rideId, Instant revokedAt) {
        List<RideShareLinkEntity> open = jpaRepository.findByRideIdAndRevokedAtIsNull(rideId);
        open.forEach(link -> link.setRevokedAt(revokedAt));
        jpaRepository.saveAll(open);
        return open.size();
    }

    @Override
    public boolean existsNotEndedForRide(String rideId) {
        return jpaRepository.existsByRideIdAndEndedAtIsNull(rideId);
    }

    @Override
    @Transactional
    public int markEnded(String rideId, Instant endedAt, Instant expiresAtCap) {
        List<RideShareLinkEntity> notEnded = jpaRepository.findByRideIdAndEndedAtIsNull(rideId);
        for (RideShareLinkEntity link : notEnded) {
            link.setEndedAt(endedAt);
            if (link.getExpiresAt().isAfter(expiresAtCap)) {
                link.setExpiresAt(expiresAtCap);
            }
        }
        jpaRepository.saveAll(notEnded);
        return notEnded.size();
    }
}
