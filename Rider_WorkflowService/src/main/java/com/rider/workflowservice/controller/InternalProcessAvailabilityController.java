package com.rider.workflowservice.controller;

import com.rider.workflowservice.dto.ProcessAvailability;
import com.rider.workflowservice.dto.ResponseObject;
import com.rider.workflowservice.security.InternalAccessConstants;
import com.rider.workflowservice.service.ProcessAvailabilityService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Service-to-service lookup used by Rider_OnboardingService's readiness check. Only a verified SERVICE token reaches it
 * ({@code JwtAuthFilter}), the gateway does not route it, and it is not in the privilege catalog on purpose. Read-only.
 */
@RestController
@Tag(name = "Internal: process availability", description = "Service-to-service only")
@RequiredArgsConstructor
public class InternalProcessAvailabilityController {

    /** Path of the lookup. */
    public static final String PATH = InternalAccessConstants.INTERNAL_PATH_PREFIX + "/process-definitions/exists";

    private final ProcessAvailabilityService availability;

    @GetMapping(PATH)
    @Operation(summary = "Whether a process definition with this key can be started for an organization",
            description = "True when a deployed, not suspended definition of the key is shared or owned by the organization.")
    @ApiResponse(responseCode = "200", description = "{processKey, exists}")
    @ApiResponse(responseCode = "400", description = "processKey or tenantId missing or blank")
    @ApiResponse(responseCode = "401", description = "No or invalid credential")
    @ApiResponse(responseCode = "403", description = "Not a backend service")
    public ResponseEntity<ResponseObject> exists(
            @Parameter(description = "Process definition key, e.g. generic-review")
            @RequestParam(name = "processKey", required = false) String processKey,
            @Parameter(description = "Organization id")
            @RequestParam(name = "tenantId", required = false) String tenantId) {
        boolean exists = availability.isAvailable(processKey, tenantId);
        return ResponseEntity.ok(ResponseObject.builder().status(true)
                .object(new ProcessAvailability(processKey.trim(), exists)).build());
    }
}
