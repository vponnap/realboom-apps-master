package com.railcab.config.internal;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.config.common.CommonResponseObject;
import com.railcab.config.security.TenantAccess;
import com.railcab.config.vehicle.VehicleTypeService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Service-to-service vehicle-type endpoints (service credential only, see {@code ServiceAuthenticationFilter}). The
 * organization comes from the verified call's {@code X-Tenant-Id}; without it only the shared types are served.
 */
@RestController
@RequestMapping("/api/v1/config/internal/vehicle-types")
@Tag(name = "Internal", description = "Used by other Rider services and by Rider_WorkflowService.")
public class InternalVehicleTypeController {

    private final VehicleTypeService vehicleTypes;

    public InternalVehicleTypeController(VehicleTypeService vehicleTypes) {
        this.vehicleTypes = vehicleTypes;
    }

    @Operation(summary = "Vehicle types",
            description = "Every vehicle type visible to the organization (own and shared, own wins per code), whether or "
                    + "not it is switched on: code, name, category, passenger capacity and the default active flag. With "
                    + "cityCode each row also says whether the type is available in that city. Read by the shared "
                    + "VehicleTypeCatalogue so a service can check that a code it is given exists.")
    @GetMapping
    public ResponseEntity<CommonResponseObject> list(@RequestParam(required = false) String cityCode) {
        // A service call without an organization is not tied to one, so the catalogue query would show every
        // organization's own types; it must see the shared ones only.
        boolean sharedOnly = TenantAccess.stamp() == null;
        return ResponseEntity.ok(CommonResponseObject.success(vehicleTypes.list(cityCode, false).stream()
                .filter(type -> !sharedOnly || type.shared())
                .map(InternalVehicleTypeView::of)
                .toList()));
    }
}
