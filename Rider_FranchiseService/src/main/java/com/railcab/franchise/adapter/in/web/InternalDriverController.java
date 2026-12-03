package com.railcab.franchise.adapter.in.web;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.franchise.adapter.in.web.DriverWebModels.AddDriverRequest;
import com.railcab.franchise.adapter.in.web.DriverWebModels.AddDriverResponse;
import com.railcab.franchise.adapter.in.web.DriverWebModels.DriverFranchiseLookupResponse;
import com.railcab.franchise.adapter.in.web.DriverWebModels.DriverFranchiseResponse;
import com.railcab.franchise.adapter.in.web.DriverWebModels.FranchiseOptionResponse;
import com.railcab.franchise.application.DriverMembershipUseCase;
import com.railcab.franchise.application.DriverMembershipUseCase.AddDriverCommand;
import com.railcab.franchise.common.CommonResponseObject;
import com.railcab.franchise.domain.driver.AddedDriver;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Service-to-service: drivers and the franchise they ride for (docs/DRIVER_FRANCHISE_SUBSCRIPTION_PLAN.md, D1–D2). Onboarding lists
 * the franchises a driver can pick and records the membership on approval; Dispatch, Ride and the subscription ask which franchise a
 * driver rides for. Reachable with the shared {@code X-Rider-Service-Token} only and not in the gateway's privilege catalogue. The
 * organization is named by the caller (a required parameter or header), never defaulted.
 */
@RestController
@RequestMapping(WebConstants.INTERNAL_BASE + "/drivers")
@Tag(name = "Drivers (internal)", description = "Driver memberships of franchises, for other services.")
public class InternalDriverController {

    private final DriverMembershipUseCase drivers;

    public InternalDriverController(DriverMembershipUseCase drivers) {
        this.drivers = drivers;
    }

    @Operation(summary = "Franchises a driver can join",
            description = "The ACTIVE franchises of the organization with the driver application, each with its city (the nearest CITY, "
                    + "MUNICIPALITY or TOWN at or above its place, else the place itself; null without a place), by city name then code.")
    @ApiResponse(responseCode = "400", description = "tenantId missing")
    @GetMapping("/franchise-options")
    public ResponseEntity<CommonResponseObject> franchiseOptions(@RequestParam String tenantId) {
        List<FranchiseOptionResponse> options = drivers.franchiseOptions(tenantId).stream()
                .map(o -> new FranchiseOptionResponse(o.franchiseId(), o.code(), o.code(), o.cityId(), o.cityName())).toList();
        return ResponseEntity.ok(CommonResponseObject.success(options));
    }

    @Operation(summary = "A franchise that takes drivers",
            description = "found is true only for an ACTIVE franchise of the organization with the driver application; its owner is "
                    + "ownerUserId (for owner onboarding).")
    @ApiResponse(responseCode = "400", description = "tenantId missing")
    @GetMapping("/franchises/{franchiseId}")
    public ResponseEntity<CommonResponseObject> franchise(@PathVariable String franchiseId, @RequestParam String tenantId) {
        DriverFranchiseLookupResponse body = drivers.driverFranchise(tenantId, franchiseId)
                .map(f -> new DriverFranchiseLookupResponse(true, f.franchiseId(), f.code(), f.name(), f.ownerUserId()))
                .orElseGet(DriverFranchiseLookupResponse::missing);
        return ResponseEntity.ok(CommonResponseObject.success(body));
    }

    @Operation(summary = "Make a driver a member of a franchise",
            description = "Idempotent: a repeat answers the existing membership with created=false. The driver never takes an agent "
                    + "place. The organization is the X-Tenant-Id header.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Membership created or already there"),
            @ApiResponse(responseCode = "400", description = "Header or field missing, or the franchise does not take drivers"),
            @ApiResponse(responseCode = "404", description = "No ACTIVE franchise of the organization with this id"),
            @ApiResponse(responseCode = "409", description = "The driver rides for another franchise of the organization")
    })
    @PostMapping("/memberships")
    public ResponseEntity<CommonResponseObject> addDriver(@RequestHeader(WebConstants.TENANT_HEADER) String tenantId,
                                                          @Valid @RequestBody AddDriverRequest request) {
        AddedDriver added = drivers.addDriver(tenantId,
                new AddDriverCommand(request.userId(), request.franchiseId(), request.name(), request.phone(), request.email()));
        return ResponseEntity.ok(CommonResponseObject.success(
                new AddDriverResponse(added.memberId(), added.franchiseId(), added.userId(), added.created())));
    }

    @Operation(summary = "The franchise a driver rides for",
            description = "found is false for a company-run driver (no ACTIVE membership in an ACTIVE franchise of the organization).")
    @ApiResponse(responseCode = "400", description = "tenantId missing")
    @GetMapping("/{userId}/franchise")
    public ResponseEntity<CommonResponseObject> franchiseOfDriver(@PathVariable String userId, @RequestParam String tenantId) {
        DriverFranchiseResponse body = drivers.franchiseOfDriver(tenantId, userId)
                .map(f -> new DriverFranchiseResponse(true, f.franchiseId(), f.code(), f.code(), f.memberSince()))
                .orElseGet(DriverFranchiseResponse::missing);
        return ResponseEntity.ok(CommonResponseObject.success(body));
    }
}
