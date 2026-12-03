package com.railcab.config.internal;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.config.city.CityService;
import com.railcab.config.common.CommonResponseObject;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Service-to-service city endpoints (service credential only, see {@code ServiceAuthenticationFilter}). The
 * organization comes from the verified call's {@code X-Tenant-Id}; without it only the shared cities are served.
 */
@RestController
@RequestMapping("/api/v1/config/internal/cities")
@Tag(name = "Internal", description = "Used by other Rider services and by Rider_WorkflowService.")
public class InternalCityController {

    private final CityService cities;

    public InternalCityController(CityService cities) {
        this.cities = cities;
    }

    @Operation(summary = "Service areas",
            description = "Active cities visible to the organization (own and shared, own wins per code) that have a "
                    + "boundary or a centre and radius. Read by the shared CityLocator to map a point to a city.")
    @GetMapping("/service-areas")
    public ResponseEntity<CommonResponseObject> serviceAreas() {
        return ResponseEntity.ok(CommonResponseObject.success(cities.serviceAreas()));
    }
}
