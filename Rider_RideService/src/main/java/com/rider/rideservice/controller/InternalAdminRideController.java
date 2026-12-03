package com.rider.rideservice.controller;

import com.rider.rideservice.dto.AdminRideRequests;
import com.rider.rideservice.dto.DisputePage;
import com.rider.rideservice.dto.ResolveDisputeRequest;
import com.rider.rideservice.service.RideDisputeConstants;
import com.rider.rideservice.service.RideDisputeService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import com.rider.rideservice.dto.RideResponse;
import com.rider.rideservice.dto.RideStatusCount;
import com.rider.rideservice.entity.RideLifecycleEntryEntity;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.repository.RideLifecycleEntryRepository;
import com.rider.rideservice.model.VehicleTypeCodes;
import com.rider.rideservice.security.TenantAccess;
import com.rider.rideservice.service.AdminRideService;
import com.rider.rideservice.service.AdminRideStatsService;
import com.rider.rideservice.time.LegacyZoneTime;
import com.rider.rideservice.time.RideTimeProperties;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;

/** Service-authenticated operations view backed by the PostgreSQL ride source of truth. */
@RestController
@RequestMapping("/api/v1/internal/admin/rides")
@RequiredArgsConstructor
public class InternalAdminRideController {
    private final EntityManager entityManager;
    private final AdminRideService adminRideService;
    private final AdminRideStatsService adminRideStatsService;
    private final RideTimeProperties timeProperties;
    private final RideLifecycleEntryRepository lifecycleEntries;
    private final RideDisputeService rideDisputeService;

    @GetMapping
    public AdminRidePage list(
            @RequestParam(required = false) String driverId,
            @RequestParam(required = false) String customerId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String vehicleType,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        // createdAt is zone-less wall-clock in the legacy zone, so the bounds are converted to it:
        // an instant/offset moves to that zone, a date means the whole legacy-zone day, zone-less stays.
        LocalDateTime fromBound = bound(from, "from", false);
        LocalDateTime toBound = bound(to, "to", true);
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));
        var where = new StringBuilder(" WHERE 1=1");
        if (hasText(driverId)) where.append(" AND r.driverId = :driverId");
        if (hasText(customerId)) where.append(" AND r.customerId = :customerId");
        String vehicle = hasText(vehicleType) ? VehicleTypeCodes.normalize(vehicleType) : null;
        if (vehicle != null) where.append(" AND r.vehicleType = :vehicleType");
        List<RideStatus> statuses = statuses(status);
        if (!statuses.isEmpty()) where.append(" AND r.status IN :statuses");
        if (fromBound != null) where.append(" AND r.createdAt >= :from");
        if (toBound != null) where.append(" AND r.createdAt <= :to");
        // Limits the list to the caller's organization (the one the admin API forwards as X-Tenant-Id).
        where.append(TenantAccess.jpqlClause("r"));
        TenantAccess.Scope scope = TenantAccess.scope();

        TypedQuery<RideRequestEntity> rows = entityManager.createQuery(
                "SELECT r FROM RideRequestEntity r" + where + " ORDER BY r.createdAt DESC",
                RideRequestEntity.class);
        TypedQuery<Long> count = entityManager.createQuery(
                "SELECT COUNT(r) FROM RideRequestEntity r" + where, Long.class);
        if (hasText(driverId)) { rows.setParameter("driverId", driverId); count.setParameter("driverId", driverId); }
        if (hasText(customerId)) { rows.setParameter("customerId", customerId); count.setParameter("customerId", customerId); }
        if (vehicle != null) {
            rows.setParameter("vehicleType", vehicle);
            count.setParameter("vehicleType", vehicle);
        }
        if (!statuses.isEmpty()) { rows.setParameter("statuses", statuses); count.setParameter("statuses", statuses); }
        if (fromBound != null) { rows.setParameter("from", fromBound); count.setParameter("from", fromBound); }
        if (toBound != null) { rows.setParameter("to", toBound); count.setParameter("to", toBound); }
        if (!scope.unrestricted() && scope.hasTenant()) {
            rows.setParameter("tenantId", scope.tenantId());
            count.setParameter("tenantId", scope.tenantId());
        }
        long total = count.getSingleResult();
        List<RideResponse> content = rows.setFirstResult(safePage * safeSize).setMaxResults(safeSize)
                .getResultList().stream().map(InternalAdminRideController::withSplit).toList();
        int pages = total == 0 ? 0 : (int) Math.ceil((double) total / safeSize);
        return new AdminRidePage(content, total, pages, safePage, safeSize);
    }

    /**
     * Ride counts by status and {@code cancelledBy} for the caller's organization, optionally within a created-at window
     * (same bounds and organization scope as {@link #list}). Aggregate only: the admin dashboard uses it instead of
     * paging through every ride.
     */
    @GetMapping("/status-counts")
    public List<RideStatusCount> statusCounts(@RequestParam(required = false) String from,
                                              @RequestParam(required = false) String to) {
        return adminRideStatsService.statusCounts(bound(from, "from", false), bound(to, "to", true));
    }

    /**
     * The ops dispute queue: the caller's organization's rides with a dispute in {@code status} (OPEN by default, or
     * ALL), newest dispute first, page size capped at 100. Rider_AdminAPI fronts it as {@code GET /api/v1/admin/rides/disputes}
     * ({@code RIDE_DISPUTE_LIST}).
     */
    @GetMapping("/disputes")
    @Operation(summary = "List ride disputes (newest first, page size max 100)")
    public DisputePage disputes(@RequestParam(required = false) String status,
                                @RequestParam(defaultValue = "0") int page,
                                @RequestParam(defaultValue = "" + RideDisputeConstants.DEFAULT_PAGE_SIZE) int size) {
        return rideDisputeService.list(status, page, size);
    }

    /**
     * Resolves a ride's OPEN dispute (ACCEPT, ADJUST with {@code finalFare}, REFUND) as the staff member in
     * {@code X-User-Id}. Rider_AdminAPI fronts it as {@code PATCH /api/v1/admin/rides/disputes/{rideId}}
     * ({@code RIDE_DISPUTE_UPDATE}). 400 bad body or no actor, 404 unknown ride, 409 no open dispute.
     */
    @PatchMapping("/{rideId}/dispute")
    @Operation(summary = "Resolve a ride's open dispute")
    public RideResponse resolveDispute(@PathVariable String rideId,
                                       @RequestHeader(value = RideDisputeConstants.ACTOR_HEADER, required = false) String actor,
                                       @RequestBody ResolveDisputeRequest body) {
        return RideResponse.from(rideDisputeService.resolve(rideId, body, actor));
    }

    @GetMapping("/{rideId}")
    public RideResponse get(@PathVariable String rideId) {
        RideRequestEntity ride = entityManager.find(RideRequestEntity.class, rideId);
        if (ride == null || !TenantAccess.canSee(ride.getTenantId())) throw new ResponseStatusException(NOT_FOUND, "Ride not found");
        return withTripTimes(withSplit(ride));
    }

    /**
     * Adds when the trip started and ended, read from the ride's lifecycle log (the ride row itself keeps no such
     * timestamps). The first entry that moved the ride to RIDE_STARTED and to RIDE_COMPLETED wins; a ride that has not
     * got there keeps null.
     */
    private RideResponse withTripTimes(RideResponse ride) {
        LocalDateTime started = null;
        LocalDateTime completed = null;
        for (RideLifecycleEntryEntity entry : lifecycleEntries.findByRideIdOrderByOccurredAtAsc(ride.id())) {
            if (started == null && RideStatus.RIDE_STARTED.name().equals(entry.getToStatus())) started = entry.getOccurredAt();
            if (completed == null && RideStatus.RIDE_COMPLETED.name().equals(entry.getToStatus())) completed = entry.getOccurredAt();
        }
        return ride.withTripTimes(started, completed);
    }

    // ── Operator overrides (Rider_AdminAPI) — see AdminRideService for the per-operation status guards.
    // Each returns the updated ride as a raw RideResponse (same shape as GET /{rideId}); 404 unknown ride,
    // 409 disallowed current status or concurrent update, 400 invalid body.

    @PostMapping("/{rideId}/cancel")
    public RideResponse cancel(@PathVariable String rideId, @RequestBody AdminRideRequests.Cancel body) {
        return RideResponse.from(adminRideService.cancel(rideId, body));
    }

    @PostMapping("/{rideId}/reassign")
    public RideResponse reassign(@PathVariable String rideId, @RequestBody AdminRideRequests.Reassign body) {
        return RideResponse.from(adminRideService.reassign(rideId, body));
    }

    @PostMapping("/{rideId}/override-fare")
    public RideResponse overrideFare(@PathVariable String rideId, @RequestBody AdminRideRequests.OverrideFare body) {
        return RideResponse.from(adminRideService.overrideFare(rideId, body));
    }

    @PostMapping("/{rideId}/cancellation-fee")
    public RideResponse overrideCancellationFee(@PathVariable String rideId,
                                                @RequestBody AdminRideRequests.OverrideCancellationFee body) {
        return RideResponse.from(adminRideService.overrideCancellationFee(rideId, body));
    }

    @PostMapping("/{rideId}/force-complete")
    public RideResponse forceComplete(@PathVariable String rideId, @RequestBody AdminRideRequests.ForceComplete body) {
        return RideResponse.from(adminRideService.forceComplete(rideId, body));
    }

    @PostMapping("/{rideId}/payment-status")
    public RideResponse paymentStatus(@PathVariable String rideId,
                                      @RequestBody AdminRideRequests.PaymentStatusUpdate body) {
        return RideResponse.from(adminRideService.updatePaymentStatus(rideId, body));
    }

    private LocalDateTime bound(String value, String name, boolean upper) {
        if (!hasText(value)) return null;
        try {
            return LegacyZoneTime.windowBound(value, upper, timeProperties.zone());
        } catch (DateTimeException e) {
            throw new ResponseStatusException(BAD_REQUEST,
                    "'" + name + "' must be an ISO date (yyyy-MM-dd) or date-time, with or without Z/offset");
        }
    }

    private static boolean hasText(String value) { return value != null && !value.isBlank(); }

    private static List<RideStatus> statuses(String value) {
        if (!hasText(value)) return List.of();
        return switch (value.trim().toLowerCase(Locale.ROOT)) {
            case "in_progress" -> List.of(RideStatus.SEARCHING, RideStatus.DRIVER_ASSIGNED,
                    RideStatus.DRIVER_ACCEPTED, RideStatus.DRIVER_ARRIVING,
                    RideStatus.DRIVER_AT_PICKUP, RideStatus.RIDE_STARTED, RideStatus.EARLY_DROP_REQUESTED,
                    RideStatus.PAYMENT_PENDING);
            case "completed" -> List.of(RideStatus.RIDE_COMPLETED, RideStatus.PAYMENT_COMPLETED, RideStatus.CLOSED);
            case "cancelled" -> List.of(RideStatus.CANCELLED, RideStatus.EXPIRED, RideStatus.NO_DRIVER);
            default -> {
                try { yield List.of(RideStatus.valueOf(value.trim().toUpperCase(Locale.ROOT))); }
                catch (IllegalArgumentException ignored) { yield List.of(); }
            }
        };
    }

    public record AdminRidePage(List<RideResponse> content, long totalElements, int totalPages,
                                int currentPage, int pageSize) {}

    /** Staff (through Rider_AdminAPI) see how the fare divided, for the finance overview; customers never do. */
    private static RideResponse withSplit(RideRequestEntity ride) {
        return RideResponse.from(ride).withSplit(ride.money(ride.getPlatformFee()), ride.money(ride.getDriverShare()));
    }
}
