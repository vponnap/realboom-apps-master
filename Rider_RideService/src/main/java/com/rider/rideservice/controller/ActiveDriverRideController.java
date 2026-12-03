package com.rider.rideservice.controller;

import com.rider.rideservice.activeride.ActiveRideLookupService;
import com.rider.rideservice.dto.RideResponse;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.shared.dto.ResponseObject;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The calling driver's current active ride (assigned through started), or a null object when there is none. */
@RestController
@RequestMapping("/api/v1/ride/rides/driver-active")
@RequiredArgsConstructor
public class ActiveDriverRideController {

    private final ActiveRideLookupService activeRideLookupService;

    @GetMapping
    public ResponseObject active(@AuthenticationPrincipal AuthPrincipal principal) {
        if (principal == null || !principal.isDriver()) {
            throw new AccessDeniedException("Driver required");
        }
        return ResponseObject.builder().status(true)
                .object(activeRideLookupService.findActiveRide(principal.userId()).map(RideResponse::from).orElse(null))
                .build();
    }
}
