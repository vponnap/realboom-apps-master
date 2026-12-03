package com.matrimonial.api.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * How a customer who signs up by themselves is treated. Everything here is a deployment setting so the flow can change
 * without a code change: switch sign-up off, make customers active at once, or let them buy a plan themselves once a
 * payment gateway exists.
 */
@Data
@Validated
@ConfigurationProperties(prefix = "app.self-registration")
public class SelfRegistrationProperties {

    /** Whether "Create account" is offered. The web and Flutter apps read this from the public config before sign-in. */
    private boolean enabled = true;

    /** Whether the customer chooses their own password at sign-up (no password is ever sent). Off: sign-in by one-time code only. */
    private boolean passwordAtSignup = true;

    /** Whether the mobile number must be verified too at sign-up (an SMS per applicant). */
    private boolean requireMobileVerification = false;

    /** Whether a self-registered profile waits in Profile Review before other members can see it. */
    private boolean profileReviewRequired = true;

    /** Whether the plans screen is available to a customer who is still waiting for a plan. */
    private boolean showPlans = true;

    /**
     * Whether a customer may buy a plan by themselves. Off by default: until a payment gateway exists, plans are assigned by
     * Ops or an agent after the offline payment, and the purchase calls are refused.
     */
    private boolean selfPurchaseEnabled = false;

    /** Whether a self-registered customer stays PENDING_ACTIVATION until staff activate them. Off: active at sign-up. */
    private boolean activationRequired = true;

    /** The organization code used by the sign-up form when none is chosen. Empty: the deployment's default. */
    private String defaultOrganizationCode = "";

    /**
     * The calling code the sign-up form puts in front of a mobile number typed without one (a national number). The onboarding
     * service only accepts a number with its country code, so the form sends "+" and digits.
     */
    @jakarta.validation.constraints.Pattern(regexp = "^\\+[1-9][0-9]{0,3}$", message = "must look like +91")
    private String defaultCountryCode = "+91";
}
