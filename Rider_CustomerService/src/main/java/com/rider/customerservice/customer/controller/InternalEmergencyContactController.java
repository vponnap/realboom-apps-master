package com.rider.customerservice.customer.controller;

import com.rider.customerservice.customer.CustomerConstants;
import com.rider.customerservice.customer.dto.EmergencyContactLookupResponse;
import com.rider.customerservice.customer.service.CustomerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Service-to-service emergency-contact lookup for Rider_RideService's SOS alerting. Ride acts as
 * itself (no customer token), so the contact can be alerted even when the SOS was not raised with
 * the customer's own bearer token.
 *
 * <p>Lives under {@code /api/v1/internal/**}, served by the dedicated service-token filter chain
 * (see SecurityConfig): only a valid {@code X-Rider-Service-Token} authenticates.
 */
@RestController
@RequestMapping(CustomerConstants.INTERNAL_CUSTOMERS_PATH)
@RequiredArgsConstructor
@Tag(name = "Internal customers", description = "Service-to-service endpoints (service token required)")
public class InternalEmergencyContactController {

    private final CustomerService customerService;

    /** Returns the customer's emergency contact, or 404 when the customer or the contact phone is missing. */
    @GetMapping("/{customerId}/emergency-contact")
    @Operation(summary = "Look up a customer's emergency contact",
            description = "Used by the SOS flow. 404 when the customer is unknown or has no emergency contact phone.")
    @ApiResponse(responseCode = "200", description = "Emergency contact found")
    @ApiResponse(responseCode = "404", description = "Unknown customer or no emergency contact phone")
    public ResponseEntity<EmergencyContactLookupResponse> getEmergencyContact(@PathVariable String customerId) {
        return ResponseEntity.ok(customerService.getEmergencyContact(customerId));
    }
}
