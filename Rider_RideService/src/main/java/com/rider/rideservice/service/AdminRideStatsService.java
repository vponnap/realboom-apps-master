package com.rider.rideservice.service;

import com.rider.rideservice.dto.RideStatusCount;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.security.TenantAccess;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Aggregates for the admin dashboard (Rider_AdminAPI), so it no longer pages through every ride to count them. Scoped
 * to the caller's organization exactly like the internal admin ride list ({@link TenantAccess#jpqlClause}), and over the
 * same optional created-at window, so the counts equal what that list would return.
 */
@Service
@RequiredArgsConstructor
public class AdminRideStatsService {

    private final EntityManager entityManager;

    /**
     * Ride counts grouped by status and {@code cancelledBy}.
     *
     * @param from inclusive lower bound on created-at (legacy-zone wall clock), or null
     * @param to   inclusive upper bound on created-at, or null
     * @return one row per (status, cancelledBy) group that has rides
     */
    @Transactional(readOnly = true)
    public List<RideStatusCount> statusCounts(LocalDateTime from, LocalDateTime to) {
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        if (from != null) where.append(" AND r.createdAt >= :from");
        if (to != null) where.append(" AND r.createdAt <= :to");
        where.append(TenantAccess.jpqlClause("r"));
        TenantAccess.Scope scope = TenantAccess.scope();

        TypedQuery<Object[]> query = entityManager.createQuery(
                "SELECT r.status, r.cancelledBy, COUNT(r) FROM RideRequestEntity r" + where
                        + " GROUP BY r.status, r.cancelledBy", Object[].class);
        if (from != null) query.setParameter("from", from);
        if (to != null) query.setParameter("to", to);
        if (!scope.unrestricted() && scope.hasTenant()) {
            query.setParameter("tenantId", scope.tenantId());
        }
        return query.getResultList().stream()
                .map(row -> new RideStatusCount(row[0] == null ? null : ((RideStatus) row[0]).name(),
                        (String) row[1], ((Number) row[2]).longValue()))
                .toList();
    }
}
