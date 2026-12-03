package com.rider.rideservice.admin.trend;

import com.rider.rideservice.security.TenantAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Service-authenticated daily ride trend for the admin dashboard (Rider_AdminAPI proxies it). Aggregate only, scoped to the
 * caller's organization exactly like the internal admin ride list.
 */
@RestController
@RequestMapping("/api/v1/internal/admin/rides/trend")
@RequiredArgsConstructor
public class InternalAdminRideTrendController {

    private final RideTrendService trendService;

    /**
     * One row per day, oldest first, today last; days without rides are zero rows.
     *
     * @param days how many days, today included (1..90, default 30)
     */
    @GetMapping
    public List<RideTrendPoint> trend(@RequestParam(required = false) Integer days) {
        TenantAccess.Scope scope = TenantAccess.scope();
        return trendService.trend(days, scope.unrestricted(), scope.tenantId());
    }
}
