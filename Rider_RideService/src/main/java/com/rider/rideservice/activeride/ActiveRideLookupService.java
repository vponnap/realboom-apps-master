package com.rider.rideservice.activeride;

import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.security.TenantAccess;
import com.rider.rideservice.shared.exception.NotFoundException;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Answers the two questions an online driver's app asks every few seconds — "which ride am I on?" (driver-active)
 * and "may I relay my position on this ride?" (location relay) — through {@link ActiveRideCache}, so an idle driver
 * no longer costs a database query per ping.
 *
 * <p>A cached "no active ride" is trusted until it expires or a lifecycle event names the driver. A cached active
 * ride id is always re-checked by primary key (still this driver's, still active, visible to the caller), so it can
 * never hand out a ride the driver has left.
 */
@Service
@RequiredArgsConstructor
public class ActiveRideLookupService {

    private final EntityManager entityManager;
    private final RideRequestRepository rideRequestRepository;
    private final ActiveRideCache cache;

    /** The driver's newest active ride visible to the caller, if any. */
    public Optional<RideRequestEntity> findActiveRide(String driverId) {
        String scopeKey = scopeKey();
        Optional<ActiveRideCache.CachedActiveRide> cached = cache.findDriverActiveRide(driverId, scopeKey);
        if (cached.isPresent()) {
            String rideId = cached.get().rideId();
            if (rideId == null) {
                return Optional.empty();
            }
            Optional<RideRequestEntity> ride = rideRequestRepository.findById(rideId)
                    .filter(r -> driverId.equals(r.getDriverId()))
                    .filter(r -> ActiveRideConstants.ACTIVE_STATUSES.contains(r.getStatus()));
            if (ride.isPresent()) {
                return ride;
            }
        }
        Optional<RideRequestEntity> active = queryActiveRide(driverId);
        cache.putDriverActiveRide(driverId, scopeKey, active.map(RideRequestEntity::getId).orElse(null));
        return active;
    }

    /**
     * The ride's access snapshot, from the cache when it holds one. Same visibility as
     * {@link RideRequestRepository#findById}: another organization's ride is reported as not found.
     *
     * @throws NotFoundException when there is no such ride for this caller
     */
    public RideAccessSnapshot loadRideAccess(String rideId) {
        Optional<RideAccessSnapshot> cached = cache.findRide(rideId);
        if (cached.isPresent()) {
            if (!TenantAccess.canSee(cached.get().tenantId())) {
                throw notFound(rideId);
            }
            return cached.get();
        }
        RideRequestEntity ride = rideRequestRepository.findById(rideId).orElseThrow(() -> notFound(rideId));
        RideAccessSnapshot snapshot = RideAccessSnapshot.of(ride);
        cache.putRide(snapshot);
        return snapshot;
    }

    /** Evicts what a lifecycle change of {@code rideId} may have made stale. */
    public void evict(String rideId, List<String> driverIds) {
        cache.evict(rideId, driverIds.stream().filter(Objects::nonNull).toList());
    }

    private Optional<RideRequestEntity> queryActiveRide(String driverId) {
        var query = entityManager.createQuery("""
            select r from RideRequestEntity r where r.driverId = :driver
            and r.status in :statuses
            """ + TenantAccess.jpqlClause("r") + " order by r.createdAt desc", RideRequestEntity.class)
                .setParameter("driver", driverId)
                .setParameter("statuses", ActiveRideConstants.ACTIVE_STATUSES);
        TenantAccess.Scope scope = TenantAccess.scope();
        if (!scope.unrestricted() && scope.hasTenant()) {
            query.setParameter("tenantId", scope.tenantId());
        }
        List<RideRequestEntity> rides = query.setMaxResults(1).getResultList();
        return rides.isEmpty() ? Optional.empty() : Optional.of(rides.getFirst());
    }

    /** The cache field for the caller's visibility, so callers with different scopes never share an answer. */
    private static String scopeKey() {
        TenantAccess.Scope scope = TenantAccess.scope();
        if (scope.unrestricted()) {
            return ActiveRideConstants.SCOPE_UNRESTRICTED;
        }
        return scope.hasTenant() ? scope.tenantId() : ActiveRideConstants.SCOPE_NO_TENANT;
    }

    private static NotFoundException notFound(String rideId) {
        return new NotFoundException("Ride not found: " + rideId);
    }
}
