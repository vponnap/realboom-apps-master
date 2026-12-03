package com.matrimonial.api.service.identity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.matrimonial.api.config.SelfRegistrationProperties;

/** The defaults are the safe ones: sign-up on, no online purchase, staff activate, no password is ever sent. */
class SelfRegistrationSettingsTest {

    @Test
    void theDefaultsKeepPlansAssignedByStaff() {
        SelfRegistrationSettings settings = new SelfRegistrationSettings(new SelfRegistrationProperties());

        assertThat(settings.enabled()).isTrue();
        assertThat(settings.passwordAtSignup()).isTrue();
        assertThat(settings.requireMobileVerification()).isFalse();
        assertThat(settings.profileReviewRequired()).isTrue();
        assertThat(settings.showPlans()).isTrue();
        assertThat(settings.selfPurchaseEnabled()).isFalse();
        assertThat(settings.activationRequired()).isTrue();
        assertThat(settings.defaultOrganizationCode()).isEmpty();
        assertThat(settings.defaultCountryCode()).isEqualTo("+91");
    }

    @Test
    void everySwitchFollowsItsProperty() {
        SelfRegistrationProperties properties = new SelfRegistrationProperties();
        properties.setEnabled(false);
        properties.setPasswordAtSignup(false);
        properties.setRequireMobileVerification(true);
        properties.setProfileReviewRequired(false);
        properties.setShowPlans(false);
        properties.setSelfPurchaseEnabled(true);
        properties.setActivationRequired(false);
        properties.setDefaultOrganizationCode("  ACME ");
        properties.setDefaultCountryCode(" +1 ");

        SelfRegistrationSettings settings = new SelfRegistrationSettings(properties);

        assertThat(settings.enabled()).isFalse();
        assertThat(settings.passwordAtSignup()).isFalse();
        assertThat(settings.requireMobileVerification()).isTrue();
        assertThat(settings.profileReviewRequired()).isFalse();
        assertThat(settings.showPlans()).isFalse();
        assertThat(settings.selfPurchaseEnabled()).isTrue();
        assertThat(settings.activationRequired()).isFalse();
        assertThat(settings.defaultOrganizationCode()).isEqualTo("ACME");
        assertThat(settings.defaultCountryCode()).isEqualTo("+1");
    }

    @Test
    void aMissingOrganizationCodeReadsAsEmpty() {
        SelfRegistrationProperties properties = new SelfRegistrationProperties();
        properties.setDefaultOrganizationCode(null);

        assertThat(new SelfRegistrationSettings(properties).defaultOrganizationCode()).isEmpty();
    }

    @Test
    void aBlankCountryCodeFallsBackToIndia() {
        SelfRegistrationProperties properties = new SelfRegistrationProperties();
        properties.setDefaultCountryCode(" ");

        assertThat(new SelfRegistrationSettings(properties).defaultCountryCode()).isEqualTo("+91");
    }
}
