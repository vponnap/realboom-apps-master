package com.rider.onboardingservice.controller;

import com.rider.onboardingservice.dto.CreateDriverSubmissionRequest;
import com.rider.onboardingservice.dto.ResponseObject;
import com.rider.onboardingservice.security.AuthPrincipal;
import com.rider.onboardingservice.security.TenantAccessConstants;
import com.rider.onboardingservice.service.DriverPlacementConstants;
import com.rider.onboardingservice.service.DriverPlacementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Staff and franchise owners onboarding a driver (guarded by {@link com.rider.onboardingservice.security.AdminJwtAuthFilter}
 * through the /admin prefix; privileges are enforced at the gateway). The organization is always the caller's token
 * organization; a caller without one is refused.
 */
@RestController
@RequestMapping("/api/v1/onboarding/admin")
@RequiredArgsConstructor
@Tag(name = "Onboarding: driver placement", description = "Staff and franchise owners onboarding a driver")
public class AdminDriverPlacementController {

    private final DriverPlacementService driverPlacement;

    @Operation(summary = "Franchises of the caller's organization a driver may join")
    @ApiResponse(responseCode = "200", description = "The franchises (franchiseId, code, name, cityId, cityName)")
    @ApiResponse(responseCode = "400", description = "The session has no organization")
    @ApiResponse(responseCode = "503", description = "Rider_FranchiseService is unavailable")
    @GetMapping("/driver-franchise-options")
    public ResponseEntity<ResponseObject> franchiseOptions(
            @RequestAttribute(value = TenantAccessConstants.ADMIN_PRINCIPAL_ATTRIBUTE, required = false) AuthPrincipal caller) {
        return ResponseEntity.ok(ResponseObject.success(driverPlacement.staffFranchiseOptions(caller)));
    }

    @Operation(summary = "Start a driver submission in the caller's organization",
            description = "Optionally in one of its franchises (checked with Rider_FranchiseService); without one the driver is company-run.")
    @ApiResponse(responseCode = "201", description = "The new submission")
    @ApiResponse(responseCode = "400", description = "No organization, or the franchise is not an active driver franchise of it")
    @ApiResponse(responseCode = "503", description = "Rider_FranchiseService is unavailable")
    @PostMapping("/driver-submissions")
    public ResponseEntity<ResponseObject> createForStaff(
            @RequestAttribute(value = TenantAccessConstants.ADMIN_PRINCIPAL_ATTRIBUTE, required = false) AuthPrincipal caller,
            @Valid @RequestBody(required = false) CreateDriverSubmissionRequest request) {
        var created = driverPlacement.createForStaff(caller, request == null ? null : request.franchiseId());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ResponseObject.success(created, DriverPlacementConstants.MSG_SUBMISSION_CREATED));
    }

    @Operation(summary = "Start a driver submission in the caller's own franchise",
            description = "For a franchise owner: the franchise must be an active driver franchise of the caller's organization "
                    + "owned by the caller; any other is answered as not found.")
    @ApiResponse(responseCode = "201", description = "The new submission")
    @ApiResponse(responseCode = "400", description = "No organization, or no franchiseId")
    @ApiResponse(responseCode = "404", description = "Not the caller's franchise")
    @ApiResponse(responseCode = "503", description = "Rider_FranchiseService is unavailable")
    @PostMapping("/franchise-driver-submissions")
    public ResponseEntity<ResponseObject> createForOwner(
            @RequestAttribute(value = TenantAccessConstants.ADMIN_PRINCIPAL_ATTRIBUTE, required = false) AuthPrincipal caller,
            @Valid @RequestBody CreateDriverSubmissionRequest request) {
        var created = driverPlacement.createForOwner(caller, request.franchiseId());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ResponseObject.success(created, DriverPlacementConstants.MSG_SUBMISSION_CREATED));
    }
}
