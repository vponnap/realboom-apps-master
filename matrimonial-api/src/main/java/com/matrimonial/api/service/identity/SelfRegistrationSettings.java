package com.matrimonial.api.service.identity;

import com.matrimonial.api.config.SelfRegistrationProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** The self-registration settings in force, read through one place so a later Ops override has a single seam to change. */
@Service
@RequiredArgsConstructor
public class SelfRegistrationSettings {

    private final SelfRegistrationProperties properties;

    public boolean enabled() {
        return properties.isEnabled();
    }

    public boolean passwordAtSignup() {
        return properties.isPasswordAtSignup();
    }

    public boolean requireMobileVerification() {
        return properties.isRequireMobileVerification();
    }

    public boolean profileReviewRequired() {
        return properties.isProfileReviewRequired();
    }

    public boolean showPlans() {
        return properties.isShowPlans();
    }

    public boolean selfPurchaseEnabled() {
        return properties.isSelfPurchaseEnabled();
    }

    public boolean activationRequired() {
        return properties.isActivationRequired();
    }

    public String defaultOrganizationCode() {
        return properties.getDefaultOrganizationCode() == null ? "" : properties.getDefaultOrganizationCode().trim();
    }

    public String defaultCountryCode() {
        String code = properties.getDefaultCountryCode();
        return code == null || code.isBlank() ? "+91" : code.trim();
    }
}
