package com.rider.dispatchservice.dispatch.controller;

import com.rider.dispatchservice.dispatch.dto.PendingOfferResponse;
import com.rider.dispatchservice.dispatch.service.DispatchConstants;
import com.rider.dispatchservice.security.TenantAccess;
import com.rider.dispatchservice.client.RideServiceClient;
import com.rider.dispatchservice.client.dto.RideDetails;
import com.rider.dispatchservice.dispatch.service.DispatchSettings;
import com.rider.dispatchservice.security.AuthPrincipal;
import com.rider.dispatchservice.shared.dto.ResponseObject;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Map;

@RestController
@RequestMapping(DispatchConstants.PENDING_OFFERS_API_PATH)
@RequiredArgsConstructor
public class PendingOfferController {
    private final JdbcTemplate jdbc;
    private final RideServiceClient rides;
    private final DispatchSettings properties;
    private final Clock clock;

    /**
     * The driver's newest open offer on a ride still searching, with its offer window ({@code offerTtlSeconds},
     * {@code expiresAt}), or a null object when there is none.
     */
    @GetMapping
    public ResponseObject pending(@AuthenticationPrincipal AuthPrincipal principal) {
        if (principal == null || !principal.isDriver()) throw new AccessDeniedException("Driver required");
        TenantAccess.Scope scope = TenantAccess.scope();
        // Only offers of the driver's own organization (plus legacy offers with none).
        String tenantClause = scope.unrestricted() ? ""
                : scope.hasTenant() ? " AND (e.tenant_id = ? OR e.tenant_id IS NULL)" : " AND e.tenant_id IS NULL";
        int ttlSeconds = properties.offerTtlSeconds();
        java.util.List<Object> args = new java.util.ArrayList<>(java.util.List.of(principal.userId(), ttlSeconds));
        if (!scope.unrestricted() && scope.hasTenant()) args.add(scope.tenantId());
        var offers = jdbc.queryForList("""
            SELECT e.ride_id, e.created_at FROM driver_ride_request_events e
            WHERE e.driver_id = ? AND e.event_type = 'OFFERED'
              AND e.created_at > CURRENT_TIMESTAMP - (? * INTERVAL '1 second')
              AND NOT EXISTS (SELECT 1 FROM driver_ride_request_events newer
                WHERE newer.driver_id = e.driver_id AND newer.ride_id = e.ride_id
                AND newer.created_at > e.created_at)
            """ + tenantClause + """
            ORDER BY e.created_at DESC LIMIT 10
            """, args.toArray());
        for (Map<String, Object> offer : offers) {
            RideDetails ride = rides.getRide(String.valueOf(offer.get("ride_id")));
            if (DispatchConstants.RIDE_STATUS_SEARCHING.equals(ride.getStatus())) {
                return ResponseObject.builder().status(true)
                        .object(new PendingOfferResponse(ride, ttlSeconds, expiresAt(offer.get("created_at"), ttlSeconds)))
                        .build();
            }
        }
        return ResponseObject.builder().status(true).object(null).build();
    }

    /** ISO-8601 UTC closing instant of an offer made at {@code createdAt} (stored on this service's clock); null if unknown. */
    private String expiresAt(Object createdAt, int ttlSeconds) {
        LocalDateTime offeredAt = createdAt instanceof Timestamp ts ? ts.toLocalDateTime()
                : createdAt instanceof LocalDateTime ldt ? ldt : null;
        return offeredAt == null ? null
                : offeredAt.plusSeconds(ttlSeconds).atZone(clock.getZone()).toInstant().toString();
    }
}
