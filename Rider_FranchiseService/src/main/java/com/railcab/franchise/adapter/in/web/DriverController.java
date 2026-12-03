package com.railcab.franchise.adapter.in.web;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.franchise.adapter.in.web.DriverWebModels.AddDriverResponse;
import com.railcab.franchise.adapter.in.web.DriverWebModels.DriverRowResponse;
import com.railcab.franchise.adapter.in.web.DriverWebModels.LinkDriverRequest;
import com.railcab.franchise.application.DriverMembershipUseCase;
import com.railcab.franchise.application.DriverMembershipUseCase.AddDriverCommand;
import com.railcab.franchise.common.CommonResponseObject;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.driver.AddedDriver;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * The drivers of a franchise: the signed-in owner's own franchise, or any franchise of the session organization for an
 * administrator. The organization and the owner come from the token only.
 */
@RestController
@RequestMapping(WebConstants.BASE)
@Tag(name = "Franchise drivers", description = "Drivers who ride for a franchise.")
public class DriverController {

    private final DriverMembershipUseCase drivers;

    public DriverController(DriverMembershipUseCase drivers) {
        this.drivers = drivers;
    }

    @Operation(summary = "List the drivers of my franchise",
            description = "One page of the ACTIVE drivers of the franchise, by name. Owner only: 404 for anyone else or a franchise that is not active.")
    @ApiResponse(responseCode = "404", description = "No such active franchise of the caller")
    @GetMapping("/{franchiseId}/drivers")
    public CommonResponseObject drivers(@PathVariable String franchiseId, @RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "20") int size) {
        return CommonResponseObject.success(drivers.driversOfOwnFranchise(CallerContext.tenant(), CallerContext.userId(), franchiseId,
                new Paging.Query(page, size)).map(DriverRowResponse::of));
    }

    @Operation(summary = "List the drivers of any franchise",
            description = "Administrator. The same page for any franchise of the session organization whatever its status (404 when there is none).")
    @ApiResponse(responseCode = "404", description = "No such franchise in the organization")
    @GetMapping("/admin/{franchiseId}/drivers")
    public CommonResponseObject adminDrivers(@PathVariable String franchiseId, @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "20") int size) {
        return CommonResponseObject.success(drivers.driversAsAdmin(CallerContext.tenant(), franchiseId, new Paging.Query(page, size))
                .map(DriverRowResponse::of));
    }

    @Operation(summary = "Link an existing driver to a franchise",
            description = "Administrator. Makes the driver an ACTIVE driver of an active franchise of the session organization that has the"
                    + " ride app; for drivers approved before franchises existed. A repeat for the same franchise answers created = false.")
    @ApiResponses({
            @ApiResponse(responseCode = "400", description = "userId missing, or the franchise does not take drivers"),
            @ApiResponse(responseCode = "404", description = "No ACTIVE franchise of the organization with this id"),
            @ApiResponse(responseCode = "409", description = "The driver rides for another franchise of the organization")
    })
    @PostMapping("/admin/{franchiseId}/drivers")
    public CommonResponseObject linkDriver(@PathVariable String franchiseId, @Valid @RequestBody LinkDriverRequest request) {
        AddedDriver added = drivers.linkDriverAsAdmin(CallerContext.tenant(), CallerContext.userId(),
                new AddDriverCommand(request.userId(), franchiseId, request.name(), request.phone(), request.email()));
        return CommonResponseObject.success(new AddDriverResponse(added.memberId(), added.franchiseId(), added.userId(), added.created()));
    }

    @Operation(summary = "Remove a driver from a franchise",
            description = "Administrator. Ends the driver's ACTIVE membership of the franchise (the driver becomes company-run and can be"
                    + " linked to another franchise). 404 for a franchise or a driver that is not there.")
    @ApiResponse(responseCode = "404", description = "No such franchise in the organization, or the driver is not an active driver of it")
    @DeleteMapping("/admin/{franchiseId}/drivers/{userId}")
    public CommonResponseObject unlinkDriver(@PathVariable String franchiseId, @PathVariable String userId) {
        drivers.unlinkDriverAsAdmin(CallerContext.tenant(), CallerContext.userId(), franchiseId, userId);
        return CommonResponseObject.success("Driver removed from the franchise", null);
    }
}
