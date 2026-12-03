package com.matrimonial.api.controller.settings;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.dto.SelfRegistrationConfigResponse;
import com.matrimonial.api.service.identity.SelfRegistrationSettings;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Self-registration switches. The first path is public (the sign-in page shows "Create account" before anyone has a token);
 * the Ops path is the same answer for staff, behind its own privilege in the gateway catalogue.
 */
@RestController
@RequiredArgsConstructor
public class SelfRegistrationConfigController {

    private final SelfRegistrationSettings settings;

    /** Public: no token, nothing secret. */
    @GetMapping(ApiPaths.SELF_REGISTRATION_CONFIG)
    public ResponseEntity<SelfRegistrationConfigResponse> publicConfig() {
        return ResponseEntity.ok(current());
    }

    /** Ops: the settings in force (read only; they change by deployment configuration). */
    @GetMapping(ApiPaths.BASE + "/ops/settings/self-registration")
    public ResponseEntity<SelfRegistrationConfigResponse> opsView() {
        return ResponseEntity.ok(current());
    }

    private SelfRegistrationConfigResponse current() {
        return new SelfRegistrationConfigResponse(settings.enabled(), settings.passwordAtSignup(), settings.requireMobileVerification(),
                settings.showPlans(), settings.selfPurchaseEnabled(), settings.activationRequired(), settings.defaultOrganizationCode(),
                settings.defaultCountryCode());
    }
}
