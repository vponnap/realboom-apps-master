package com.rider.dispatchservice.driver.controller;

import com.rider.dispatchservice.driver.DriverConstants;
import com.rider.dispatchservice.driver.dto.DriverUpiIdResponse;
import com.rider.dispatchservice.driver.service.DriverPayoutAccountService;
import com.rider.dispatchservice.security.AuthPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Service-to-service (X-Rider-Service-Token, ROLE_SERVICE, see SecurityConfig; not routed by the gateway): Rider_RideService reads a
 * driver's own UPI id so the ride's customer can pay the driver directly (docs/DRIVER_FRANCHISE_SUBSCRIPTION_PLAN.md, D12). The
 * organization is the X-Tenant-Id header the service token carries; it is required.
 */
@RestController
@RequestMapping(DriverConstants.INTERNAL_DRIVERS_API_PATH)
@RequiredArgsConstructor
public class InternalDriverUpiController {

    private final DriverPayoutAccountService payoutAccounts;

    @Operation(summary = "A driver's UPI id (internal)",
            description = "The driver's own UPI id in the organization of X-Tenant-Id (required, 400 without it); upiId is null when "
                    + "the driver has none; 404 when the driver is unknown or of another organization.")
    @GetMapping(DriverConstants.UPI_ID_SUB_PATH)
    public DriverUpiIdResponse upiId(@PathVariable String driverId, @AuthenticationPrincipal AuthPrincipal caller) {
        return new DriverUpiIdResponse(driverId,
                payoutAccounts.upiIdInOrganization(driverId, caller == null ? null : caller.tenantId()));
    }
}
