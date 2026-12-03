package com.rider.customerservice.corporate.controller;

import com.rider.customerservice.corporate.CorporateConstants;
import com.rider.customerservice.corporate.dto.CorporateAccountDetailsResponse;
import com.rider.customerservice.corporate.dto.CorporateAccountResponse;
import com.rider.customerservice.corporate.dto.CorporateEmployeeResponse;
import com.rider.customerservice.corporate.dto.CorporateEnrollmentResponse;
import com.rider.customerservice.corporate.dto.CreateCorporateRequest;
import com.rider.customerservice.corporate.dto.EnrollEmployeeRequest;
import com.rider.customerservice.corporate.service.CorporateService;
import com.rider.customerservice.security.OwnershipGuard;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Ported from Rider_BookingsAPI's corporate/CorporateController.java — same paths, now served under /api/v1/customer like every other
 * controller here), same createAccount/enrollEmployee reach (the monolith enforced no
 * caller restriction on either — an ops/HR action, not customer self-service, so that's
 * carried over as-is). The two customer-facing reads add {@link OwnershipGuard#requireSelf}
 * since the monolith's controller had no auth at all; the app itself only ever calls those
 * two with the logged-in customer's own id.
 */
@RestController
@RequestMapping(CorporateConstants.CORPORATE_PATH)
@RequiredArgsConstructor
public class CorporateController {

    private final CorporateService corporateService;

    @PostMapping
    public ResponseEntity<CorporateAccountResponse> createAccount(@RequestBody CreateCorporateRequest req) {
        return ResponseEntity.ok(corporateService.createAccount(req));
    }

    @PostMapping("/enroll")
    public ResponseEntity<CorporateEmployeeResponse> enrollEmployee(@RequestBody EnrollEmployeeRequest req) {
        return ResponseEntity.ok(corporateService.enrollEmployee(req));
    }

    @GetMapping("/{accountId}")
    public ResponseEntity<CorporateAccountDetailsResponse> getAccountDetails(@PathVariable String accountId) {
        return ResponseEntity.ok(corporateService.getAccountDetails(accountId));
    }

    @GetMapping("/customer/{customerId}")
    public ResponseEntity<CorporateEnrollmentResponse> getCorporateForCustomer(@PathVariable String customerId) {
        OwnershipGuard.requireSelf(customerId);
        return ResponseEntity.ok(corporateService.getCorporateForCustomer(customerId));
    }

    @DeleteMapping("/customer/{customerId}/enroll")
    public ResponseEntity<CorporateEmployeeResponse> deactivateEmployee(@PathVariable String customerId) {
        OwnershipGuard.requireSelf(customerId);
        return ResponseEntity.ok(corporateService.deactivateEmployee(customerId));
    }
}
