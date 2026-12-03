package com.rider.admin.ridedispute.adapter.in.web;


import com.rider.admin.shared.money.Money;
import com.rider.admin.ridedispute.application.RideDisputeService;
import com.rider.admin.ridedispute.domain.DisputeStatus;
import com.rider.admin.shared.dto.ResponseObject;
import com.rider.admin.shared.security.AuthContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Ops queue of early-drop rides under dispute, a facade over RideService's internal dispute API. The gateway checks
 * RIDE_DISPUTE_LIST (GET) and RIDE_DISPUTE_UPDATE (PATCH); the organization and the acting admin come from the token.
 */
@RestController
@RequestMapping(RideDisputeWebConstants.DISPUTES_PATH)
@Tag(name = "Ride disputes", description = "Early-drop rides waiting for an ops decision")
public class RideDisputeController {

    private final RideDisputeService disputes;

    public RideDisputeController(RideDisputeService disputes) {
        this.disputes = disputes;
    }

    @GetMapping
    @Operation(summary = "Disputed rides of the session organization, newest first {content, totalElements, totalPages, page, size}")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "One page of the queue (size max 100)"),
            @ApiResponse(responseCode = "400", description = "Unknown status"),
            @ApiResponse(responseCode = "503", description = "RideService is unavailable")
    })
    public ResponseEntity<ResponseObject> list(
            @Parameter(description = "OPEN (default), RESOLVED_ACCEPTED, RESOLVED_ADJUSTED or RESOLVED_REFUNDED")
            @RequestParam(required = false) DisputeStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = RideDisputeWebConstants.DEFAULT_PAGE_SIZE) int size) {
        return ResponseEntity.ok(ResponseObject.success(DisputedRideView.Page.of(disputes.list(status, page, size))));
    }

    @PatchMapping(RideDisputeWebConstants.DISPUTE_PATH)
    @Operation(summary = "Resolve a dispute {resolution: ACCEPT|ADJUST|REFUND, finalFare? {code, value} (ADJUST), note}")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The ride after the decision"),
            @ApiResponse(responseCode = "400", description = "VALIDATION_ERROR, or RideService refused the decision"),
            @ApiResponse(responseCode = "404", description = "No such ride in the session organization"),
            @ApiResponse(responseCode = "409", description = "The ride has no open dispute"),
            @ApiResponse(responseCode = "503", description = "RideService is unavailable")
    })
    public ResponseEntity<ResponseObject> resolve(@PathVariable String rideId,
                                                  @Valid @RequestBody ResolveRideDisputeRequest request,
                                                  @AuthenticationPrincipal AuthContext auth) {
        return ResponseEntity.ok(ResponseObject.success(DisputedRideView.of(disputes.resolve(rideId, request.resolution(),
                Money.valueOf(request.finalFare()), Money.codeOf(request.finalFare()), request.note(),
                auth == null ? null : auth.getUserId()))));
    }
}
