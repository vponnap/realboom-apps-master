package com.rider.rideservice.share.service;

import com.rider.rideservice.security.TenantAccess;
import com.rider.rideservice.share.entity.RideShareLinkEntity;
import com.rider.rideservice.share.repository.RideShareLinkRepository;

import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Test double of {@link RideShareLinkRepository} with the same semantics as the JPA adapter. */
class InMemoryShareLinkRepository implements RideShareLinkRepository {

    final Map<String, RideShareLinkEntity> rows = new LinkedHashMap<>();

    @Override
    public RideShareLinkEntity save(RideShareLinkEntity link) {
        rows.put(link.getId(), link);
        return link;
    }

    @Override
    public Optional<RideShareLinkEntity> findByTokenHash(String tokenHash) {
        return rows.values().stream().filter(l -> l.getTokenHash().equals(tokenHash)).findFirst();
    }

    @Override
    public List<RideShareLinkEntity> findActiveForRide(String rideId, Instant now) {
        return rows.values().stream()
                .filter(l -> l.getRideId().equals(rideId) && l.activeAt(now) && TenantAccess.canSee(l.getTenantId()))
                .sorted(Comparator.comparing(RideShareLinkEntity::getCreatedAt))
                .toList();
    }

    @Override
    public int revokeAllForRide(String rideId, Instant revokedAt) {
        int n = 0;
        for (RideShareLinkEntity l : rows.values()) {
            if (l.getRideId().equals(rideId) && l.getRevokedAt() == null) {
                l.setRevokedAt(revokedAt);
                n++;
            }
        }
        return n;
    }

    @Override
    public boolean existsNotEndedForRide(String rideId) {
        return rows.values().stream().anyMatch(l -> l.getRideId().equals(rideId) && l.getEndedAt() == null);
    }

    @Override
    public int markEnded(String rideId, Instant endedAt, Instant expiresAtCap) {
        int n = 0;
        for (RideShareLinkEntity l : rows.values()) {
            if (l.getRideId().equals(rideId) && l.getEndedAt() == null) {
                l.setEndedAt(endedAt);
                if (l.getExpiresAt().isAfter(expiresAtCap)) {
                    l.setExpiresAt(expiresAtCap);
                }
                n++;
            }
        }
        return n;
    }
}
