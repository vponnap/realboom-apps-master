package com.matrimonial.api.controller.agent;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.domain.ConsentPurpose;
import com.matrimonial.api.dto.franchise.ConsentOtpVerifyRequest;
import com.matrimonial.api.dto.franchise.ConsentSignedFormRequest;
import com.matrimonial.api.dto.franchise.CustomerConsentResponse;
import com.matrimonial.api.service.agent.CustomerConsentService;
import com.matrimonial.api.service.identity.CallerTenant;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Consent of a customer an agent created (DPDP Act 2023): a code texted to the customer's own mobile, or a scanned signed form.
 * The organization comes from the token and a franchise person only reaches customers of their own franchises. Which privilege
 * allows each call is in the gateway's catalogue.
 */
@RestController
@RequestMapping(ApiPaths.BASE + "/agent/customers/{userId}")
@RequiredArgsConstructor
public class CustomerConsentController {

    private final CustomerConsentService consentService;

    /** Texts a code to the customer's mobile (the number stored when the customer was created). */
    @PostMapping("/consent/otp")
    public ResponseEntity<Void> sendOtp(Authentication authentication, @PathVariable String userId) {
        consentService.sendOtp(CallerTenant.of(authentication), userId);
        return ResponseEntity.noContent().build();
    }

    /** Checks the code and records the consent. */
    @PostMapping("/consent/otp/verify")
    public ResponseEntity<List<CustomerConsentResponse>> verifyOtp(Authentication authentication, @PathVariable String userId,
                                                                    @Valid @RequestBody ConsentOtpVerifyRequest request) {
        return ResponseEntity.ok(consentService.verifyOtpAndRecord(CallerTenant.of(authentication), authentication.getName(),
                userId, request.code(), request.purposes()).stream().map(CustomerConsentResponse::of).toList());
    }

    /** Records consent evidenced by a scanned signed form. */
    @PostMapping("/consent/signed-form")
    public ResponseEntity<List<CustomerConsentResponse>> signedForm(Authentication authentication, @PathVariable String userId,
                                                                     @Valid @RequestBody ConsentSignedFormRequest request) {
        return ResponseEntity.ok(consentService.recordSignedForm(CallerTenant.of(authentication), authentication.getName(),
                userId, request.evidenceDocumentId(), request.purposes()).stream().map(CustomerConsentResponse::of).toList());
    }

    @GetMapping("/consents")
    public ResponseEntity<List<CustomerConsentResponse>> list(Authentication authentication, @PathVariable String userId) {
        return ResponseEntity.ok(consentService.list(CallerTenant.of(authentication), userId).stream()
                .map(CustomerConsentResponse::of).toList());
    }

    /** Records that the customer withdrew one consent. */
    @DeleteMapping("/consents/{purpose}")
    public ResponseEntity<CustomerConsentResponse> withdraw(Authentication authentication, @PathVariable String userId,
                                                             @PathVariable ConsentPurpose purpose) {
        return ResponseEntity.ok(CustomerConsentResponse.of(consentService.withdraw(CallerTenant.of(authentication), userId, purpose)));
    }
}
