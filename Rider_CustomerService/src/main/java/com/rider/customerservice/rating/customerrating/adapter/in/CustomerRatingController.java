package com.rider.customerservice.rating.customerrating.adapter.in;

import com.rider.customerservice.rating.customerrating.application.CustomerRatingService;
import com.rider.customerservice.rating.customerrating.application.SubmitCustomerRatingCommand;
import com.rider.customerservice.security.AuthPrincipal;
import com.rider.customerservice.security.OwnershipGuard;
import com.rider.customerservice.security.TenantAccess;
import com.rider.customerservice.shared.constants.ApiPathConstants;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The driver rates the customer of a ride they drove. */
@RestController
@RequestMapping(ApiPathConstants.CUSTOMER_API_BASE)
@RequiredArgsConstructor
@Tag(name = "Customer ratings", description = "Ratings of customers given by their drivers")
public class CustomerRatingController {

    private final CustomerRatingService customerRatingService;

    @Operation(summary = "Rate the customer of a ride (driver)",
            description = "The caller must be the ride's driver (DRIVER token) and the ride finished (RIDE_COMPLETED, "
                    + "PAYMENT_PENDING, PAYMENT_COMPLETED, CLOSED or PAYMENT_FAILED). The customer is taken from the "
                    + "ride. One rating per ride.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Rating stored"),
            @ApiResponse(responseCode = "400", description = "rating missing or outside 1..5, or comment over 500 characters"),
            @ApiResponse(responseCode = "403", description = "Caller is not a driver, or not this ride's driver"),
            @ApiResponse(responseCode = "404", description = "Ride not found"),
            @ApiResponse(responseCode = "409", description = "Ride not finished yet, or already rated"),
            @ApiResponse(responseCode = "503", description = "Ride service unavailable")
    })
    @PostMapping(CustomerRatingApiConstants.CUSTOMER_RATING_PATH)
    public ResponseEntity<CustomerRatingResponse> rateCustomer(
            @PathVariable String rideId,
            @Valid @RequestBody SubmitCustomerRatingRequest request,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader) {
        AuthPrincipal caller = OwnershipGuard.currentPrincipal();
        SubmitCustomerRatingCommand command = new SubmitCustomerRatingCommand(rideId, caller.userId(),
                caller.isDriver(), TenantAccess.stamp(), authorizationHeader, request.rating(), request.comment());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(CustomerRatingResponse.from(customerRatingService.submit(command)));
    }
}
