package com.matrimonial.api.controller.ops.customer;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.dto.ActivateCustomerRequest;
import com.matrimonial.api.dto.CreditBalanceResponse;
import com.matrimonial.api.dto.CustomerActivationResponse;
import com.matrimonial.api.dto.GrantCreditsRequest;
import com.matrimonial.api.service.ops.CustomerActivationService;
import com.matrimonial.api.dto.PendingCustomerResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Offline-payment activation and manual credit top-ups - see CustomerActivationService. */
@RestController
@RequestMapping(ApiPaths.BASE + "/ops/customers")
@RequiredArgsConstructor
public class OpsCustomerActivationController {

    private final CustomerActivationService customerActivationService;

    @GetMapping("/pending-activation")
    public ResponseEntity<Page<PendingCustomerResponse>> listPending(@PageableDefault(size = 20) Pageable pageable,
            @org.springframework.web.bind.annotation.RequestParam(required = false) com.matrimonial.api.domain.DomainEnums.RegistrationSource source) {
        return ResponseEntity.ok(customerActivationService.listPending(pageable, source));
    }

    @PostMapping("/{userId}/activate")
    public ResponseEntity<CustomerActivationResponse> activate(Authentication authentication,
                                                               @PathVariable String userId,
                                                               @Valid @RequestBody ActivateCustomerRequest request) {
        return ResponseEntity.ok(customerActivationService.activate(authentication.getName(), userId, request));
    }

    @PostMapping("/{userId}/credits")
    public ResponseEntity<CreditBalanceResponse> grantCredits(Authentication authentication,
                                                              @PathVariable String userId,
                                                              @Valid @RequestBody GrantCreditsRequest request) {
        return ResponseEntity.ok(customerActivationService.grantCredits(authentication.getName(), userId, request));
    }
}
