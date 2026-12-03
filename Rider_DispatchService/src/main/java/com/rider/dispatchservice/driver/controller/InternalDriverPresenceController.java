package com.rider.dispatchservice.driver.controller;

import com.rider.dispatchservice.driver.DriverConstants;
import com.rider.dispatchservice.driver.dto.StaleDriverResponse;
import com.rider.dispatchservice.driver.service.DriverPresenceService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Service-to-service endpoint used by Rider_LocationService's stale-driver sweeper. Secured by the
 * X-Rider-Service-Token header (ROLE_SERVICE, see SecurityConfig). Not meant for the gateway.
 */
@RestController
@RequestMapping(DriverConstants.INTERNAL_DRIVERS_API_PATH)
@RequiredArgsConstructor
public class InternalDriverPresenceController {

    private final DriverPresenceService driverPresenceService;

    /** Takes the driver OFFLINE if (and only if) they are AVAILABLE; returns what was done. */
    @PostMapping("/{driverId}/stale-offline")
    public StaleDriverResponse staleOffline(@PathVariable String driverId) {
        return new StaleDriverResponse(driverId, driverPresenceService.markOfflineIfAvailable(driverId));
    }
}
