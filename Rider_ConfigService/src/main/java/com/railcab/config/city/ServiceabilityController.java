package com.railcab.config.city;

import java.math.BigDecimal;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.config.common.CommonResponseObject;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;

/** Admin serviceability check. Privilege {@code CONFIG_SERVICEABILITY_READ} is enforced at the gateway. */
@RestController
@RequestMapping("/api/v1/config/serviceability")
@Tag(name = "Serviceability", description = "Which city, service area and settings apply at a map point.")
public class ServiceabilityController {

    private final ServiceabilityService serviceability;

    public ServiceabilityController(ServiceabilityService serviceability) {
        this.serviceability = serviceability;
    }

    @Operation(summary = "Check a map point",
            description = "The caller organization's city containing the point (own city wins over a shared one), "
                    + "whether bookings are taken there, and the effective city-dependent settings with their source "
                    + "(CITY, GLOBAL or DEFAULT). Outside every city: serviceable=false and the global values.")
    @GetMapping
    public ResponseEntity<CommonResponseObject> check(
            @Parameter(description = "Latitude, -90..90", example = "17.385") @RequestParam(required = false) BigDecimal lat,
            @Parameter(description = "Longitude, -180..180", example = "78.4867") @RequestParam(required = false) BigDecimal lng) {
        return ResponseEntity.ok(CommonResponseObject.success(serviceability.check(lat, lng)));
    }
}
