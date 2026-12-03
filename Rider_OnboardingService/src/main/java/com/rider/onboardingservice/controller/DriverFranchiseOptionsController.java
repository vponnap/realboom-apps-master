package com.rider.onboardingservice.controller;

import com.rider.onboardingservice.dto.ResponseObject;
import com.rider.onboardingservice.service.DriverPlacementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Locale;

/**
 * Public, like the rest of the applicant flow: the franchises a driver applicant may join in the organization they chose,
 * for the "Where will you drive?" step. Only public franchise data (id, code, name, city) is returned.
 */
@RestController
@RequestMapping("/api/v1/onboarding/{type}")
@RequiredArgsConstructor
@Tag(name = "Onboarding: applicant", description = "Public applicant flow")
public class DriverFranchiseOptionsController {

    private final DriverPlacementService driverPlacement;

    @Operation(summary = "Franchises a driver applicant may join",
            description = "Active franchises with the driver application of the organization named by its public code, or of the "
                    + "only eligible organization when no code is given; empty when no organization is eligible.")
    @ApiResponse(responseCode = "200", description = "The franchises (franchiseId, code, name, cityId, cityName)")
    @ApiResponse(responseCode = "400", description = "Not a driver type, or the organization code is missing, invalid or not eligible")
    @ApiResponse(responseCode = "503", description = "Rider_UAM or Rider_FranchiseService is unavailable")
    @GetMapping("/franchise-options")
    public ResponseEntity<ResponseObject> franchiseOptions(
            @PathVariable("type") String type,
            @Parameter(description = "Public code of the chosen organization")
            @RequestParam(value = "organizationCode", required = false) String organizationCode) {
        return ResponseEntity.ok(ResponseObject.success(
                driverPlacement.publicFranchiseOptions(type.toUpperCase(Locale.ROOT), organizationCode)));
    }
}
