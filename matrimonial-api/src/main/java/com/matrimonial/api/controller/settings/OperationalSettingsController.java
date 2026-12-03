package com.matrimonial.api.controller.settings;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.dto.AccountLimitsRequest;
import com.matrimonial.api.dto.OnboardingFeeSettingsRequest;
import com.matrimonial.api.dto.ProfileModerationSettingsRequest;
import com.matrimonial.api.dto.BoostSettingsRequest;
import com.matrimonial.api.dto.InterestSettingsRequest;
import com.matrimonial.api.dto.MatchingWeightsRequest;
import com.matrimonial.api.dto.OperationalSettingsResponse;
import com.matrimonial.api.dto.PaymentGatewaySettingsRequest;
import com.matrimonial.api.dto.RateLimitSettingsRequest;
import com.matrimonial.api.service.config.OperationalSettingsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE + "/ops/settings")
@RequiredArgsConstructor
public class OperationalSettingsController {

    private final OperationalSettingsService operationalSettingsService;

    @GetMapping
    public ResponseEntity<OperationalSettingsResponse> getSettings() {
        return ResponseEntity.ok(operationalSettingsService.getSettings());
    }

    @PutMapping("/matching-weights")
    public ResponseEntity<OperationalSettingsResponse> updateMatchingWeights(Authentication authentication,
            @Valid @RequestBody MatchingWeightsRequest request) {
        return ResponseEntity.ok(operationalSettingsService.updateMatchingWeights(request, authentication.getName()));
    }

    @PutMapping("/interest")
    public ResponseEntity<OperationalSettingsResponse> updateInterestSettings(Authentication authentication,
            @Valid @RequestBody InterestSettingsRequest request) {
        return ResponseEntity.ok(operationalSettingsService.updateInterestSettings(request, authentication.getName()));
    }

    @PutMapping("/boost")
    public ResponseEntity<OperationalSettingsResponse> updateBoostSettings(Authentication authentication,
            @Valid @RequestBody BoostSettingsRequest request) {
        return ResponseEntity.ok(operationalSettingsService.updateBoostSettings(request, authentication.getName()));
    }

    @PutMapping("/rate-limits")
    public ResponseEntity<OperationalSettingsResponse> updateRateLimitSettings(Authentication authentication,
            @Valid @RequestBody RateLimitSettingsRequest request) {
        return ResponseEntity.ok(operationalSettingsService.updateRateLimitSettings(request, authentication.getName()));
    }

    @PutMapping("/payment-gateway")
    public ResponseEntity<OperationalSettingsResponse> updatePaymentGatewaySettings(Authentication authentication,
            @Valid @RequestBody PaymentGatewaySettingsRequest request) {
        return ResponseEntity.ok(operationalSettingsService.updatePaymentGatewaySettings(request, authentication.getName()));
    }

    /** What onboarding a customer costs - see OperationalSettings.onboardingFeeAmount. */
    @PutMapping("/onboarding-fee")
    public ResponseEntity<OperationalSettingsResponse> updateOnboardingFee(Authentication authentication,
            @Valid @RequestBody OnboardingFeeSettingsRequest request) {
        return ResponseEntity.ok(
                operationalSettingsService.updateOnboardingFeeSettings(request, authentication.getName()));
    }

    /** Whether new profiles skip the review queue - see OperationalSettings.autoApproveProfiles. */
    @PutMapping("/profile-moderation")
    public ResponseEntity<OperationalSettingsResponse> updateProfileModeration(Authentication authentication,
            @Valid @RequestBody ProfileModerationSettingsRequest request) {
        return ResponseEntity.ok(
                operationalSettingsService.updateProfileModerationSettings(request, authentication.getName()));
    }

    @PutMapping("/account-limits")
    public ResponseEntity<OperationalSettingsResponse> updateAccountLimits(Authentication authentication,
            @Valid @RequestBody AccountLimitsRequest request) {
        return ResponseEntity.ok(operationalSettingsService.updateAccountLimits(request, authentication.getName()));
    }
}
