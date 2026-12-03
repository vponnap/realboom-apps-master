package com.rider.dispatchservice.driver.controller;

import com.rider.dispatchservice.driver.DriverConstants;
import com.rider.dispatchservice.driver.dto.PayoutAccountRequest;
import com.rider.dispatchservice.driver.dto.PayoutAccountResponse;
import com.rider.dispatchservice.driver.service.DriverPayoutAccountService;
import com.rider.dispatchservice.security.AuthPrincipal;
import com.rider.dispatchservice.shared.dto.ResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** A driver's payout bank account (account number masked on the way out). A driver may reach only their own. */
@RestController
@RequestMapping(DriverConstants.DRIVERS_API_PATH + DriverConstants.PAYOUT_ACCOUNT_SUB_PATH)
@RequiredArgsConstructor
public class DriverPayoutAccountController {

    private final DriverPayoutAccountService payoutAccountService;

    @Operation(summary = "Read a driver's payout bank account (masked); object is null when none is on file")
    @GetMapping
    public ResponseEntity<ResponseObject> get(@AuthenticationPrincipal AuthPrincipal caller,
                                              @PathVariable String driverId) {
        PayoutAccountResponse account = payoutAccountService.get(caller, driverId);
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(account).build());
    }

    @Operation(summary = "Create or replace a driver's payout bank account")
    @PutMapping
    public ResponseEntity<ResponseObject> upsert(@AuthenticationPrincipal AuthPrincipal caller,
                                                 @PathVariable String driverId,
                                                 @Valid @RequestBody PayoutAccountRequest request) {
        PayoutAccountResponse account = payoutAccountService.upsert(caller, driverId, request);
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(account).build());
    }
}
