package com.matrimonial.api.controller.agent;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.dto.AgentAddCustomerRequest;
import com.matrimonial.api.dto.AgentCollectFeeRequest;
import com.matrimonial.api.dto.AgentCustomerResponse;
import com.matrimonial.api.dto.AgentReferralResponse;
import com.matrimonial.api.dto.AgentResponse;
import com.matrimonial.api.dto.OnboardingFeeResponse;
import com.matrimonial.api.service.agent.AgentService;
import com.matrimonial.api.service.identity.CallerTenant;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** What an agent/associate can do for themselves - see AgentService. */
@RestController
@RequestMapping(ApiPaths.BASE + "/agent")
@RequiredArgsConstructor
public class AgentController {

    private final AgentService agentService;

    @GetMapping("/me")
    public ResponseEntity<AgentResponse> me(Authentication authentication) {
        return ResponseEntity.ok(agentService.getMe(authentication.getName()));
    }

    /** What onboarding a customer costs, so the add-customer form can show what to collect. */
    @GetMapping("/onboarding-fee")
    public ResponseEntity<OnboardingFeeResponse> onboardingFee() {
        return ResponseEntity.ok(agentService.onboardingFee());
    }

    @GetMapping("/referrals")
    public ResponseEntity<Page<AgentReferralResponse>> referrals(Authentication authentication,
                                                                 @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(agentService.listMyReferrals(authentication.getName(), pageable));
    }

    @PostMapping("/customers")
    public ResponseEntity<AgentCustomerResponse> addCustomer(Authentication authentication,
                                                             @Valid @RequestBody AgentAddCustomerRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(agentService.addCustomer(authentication.getName(), CallerTenant.of(authentication), request));
    }

    /** Collects the fee later from a customer this agent added who is still awaiting payment, and activates them per policy. */
    @PostMapping("/customers/{userId}/fee")
    public ResponseEntity<AgentCustomerResponse> collectFee(Authentication authentication, @PathVariable String userId,
                                                            @Valid @RequestBody AgentCollectFeeRequest request) {
        return ResponseEntity.ok(agentService.collectFee(authentication.getName(), userId, request));
    }
}
