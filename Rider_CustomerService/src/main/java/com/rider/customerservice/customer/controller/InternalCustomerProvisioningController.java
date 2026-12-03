package com.rider.customerservice.customer.controller;

import com.rider.customerservice.customer.CustomerConstants;
import com.rider.customerservice.customer.dto.CreateCustomerRequest;
import com.rider.customerservice.customer.dto.CustomerProfileResponse;
import com.rider.customerservice.customer.service.CustomerService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Service-to-service profile creation for Rider_OnboardingService. When an onboarding submission
 * is approved, Onboarding creates the UAM account and then this profile row, acting as itself: the
 * new customer has no session yet, so there is no user token to present.
 *
 * <p>It lives under {@code /api/v1/internal/**}, which is served by the dedicated service-token
 * filter chain (see SecurityConfig): only a valid {@code X-Rider-Service-Token} authenticates, and
 * an end-user bearer token can never reach it. The public {@code POST /api/v1/customers} needs a
 * user JWT, which is why the onboarding call used to fail with 401 "Authentication required".
 */
@RestController
@RequestMapping(CustomerConstants.INTERNAL_CUSTOMERS_PATH)
@RequiredArgsConstructor
public class InternalCustomerProvisioningController {

    private final CustomerService customerService;

    /** Same behaviour as the public create, including the "already exists" answer that makes a retry idempotent. */
    @PostMapping
    public ResponseEntity<CustomerProfileResponse> create(@Valid @RequestBody CreateCustomerRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(customerService.createCustomer(request));
    }
}
